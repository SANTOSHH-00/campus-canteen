/**
 * AI Context Service for QuickBite – MunchMate
 * Retrieves verified, authoritative MongoDB data to ground MunchMate AI responses.
 * Enforces strict student data isolation and multi-identifier ownership verification.
 * Supports personalized time-of-day greetings and robust active order retrieval (waiting, preparing, ready).
 */

const Order = require('../models/Order');
const Canteen = require('../models/Canteen');
const Item = require('../models/Item');
const User = require('../models/User');
const Cart = require('../models/Cart');
const { TERMINAL_STATUSES, buildOrderTimeline, resolveStudentIdentities, buildOrderOwnershipFilter } = require('./aiToolsService');
const { getStudentMemory, computeOrderingContext } = require('./aiMemoryService');
const { INTENTS, classifyIntent } = require('./aiIntentService');

const ACTIVE_STATUS_LIST = [
  'NEW', 'WAITING', 'PLACED', 'PENDING', 'CONFIRMED', 'ACCEPTED', 'PREPARING', 'READY', 'READY_FOR_PICKUP',
  'new', 'waiting', 'placed', 'pending', 'confirmed', 'accepted', 'preparing', 'ready', 'ready_for_pickup',
  'Ready for Pickup', 'Waiting', 'Preparing', 'Placed', 'Pending', 'Confirmed', 'Accepted'
];

let cachedCanteens = null;
let cachedCanteensTimestamp = 0;
const CANTEEN_CACHE_TTL_MS = 3 * 60 * 1000; // 3 minutes

let cachedPopularItems = null;
let cachedPopularItemsTimestamp = 0;
const ITEM_CACHE_TTL_MS = 3 * 60 * 1000; // 3 minutes

async function getCachedCanteens() {
  const now = Date.now();
  if (cachedCanteens && (now - cachedCanteensTimestamp < CANTEEN_CACHE_TTL_MS)) {
    return cachedCanteens;
  }
  try {
    const canteens = await Canteen.find({}).lean();
    cachedCanteens = canteens || [];
    cachedCanteensTimestamp = now;
    return cachedCanteens;
  } catch (err) {
    console.warn('[AiContextService] Failed to refresh canteens cache:', err.message);
    return cachedCanteens || [];
  }
}

async function getCachedPopularItems() {
  const now = Date.now();
  if (cachedPopularItems && (now - cachedPopularItemsTimestamp < ITEM_CACHE_TTL_MS)) {
    return cachedPopularItems;
  }
  try {
    const items = await Item.find({ available: true })
      .sort({ rating: -1, orderCount: -1 })
      .limit(15)
      .lean();
    cachedPopularItems = items || [];
    cachedPopularItemsTimestamp = now;
    return cachedPopularItems;
  } catch (err) {
    console.warn('[AiContextService] Failed to refresh items cache:', err.message);
    return cachedPopularItems || [];
  }
}

/**
 * Returns a human-friendly status description accurately matching order lifecycle
 */
function getStatusHumanDescription(status, orderId, tokenNumber) {
  const s = (status || '').toUpperCase().trim();
  if (['NEW', 'WAITING', 'PLACED', 'PENDING'].includes(s)) {
    return `Your order #${orderId} is currently waiting for the canteen to accept it.`;
  }
  if (['CONFIRMED', 'ACCEPTED'].includes(s)) {
    return `Your order #${orderId} has been accepted and is queued for preparation.`;
  }
  if (['PREPARING'].includes(s)) {
    return `Your order #${orderId} is currently being prepared by the canteen kitchen.`;
  }
  if (['READY', 'READY_FOR_PICKUP'].includes(s)) {
    return `Your order #${orderId} is ready for pickup! Please show token #${tokenNumber} at the counter.`;
  }
  if (['COMPLETED', 'PICKED_UP'].includes(s)) {
    return `Your order #${orderId} was completed and picked up.`;
  }
  if (['CANCELLED'].includes(s)) {
    return `Your order #${orderId} was cancelled.`;
  }
  return `Your order #${orderId} status is ${status}.`;
}

/**
 * Maps a MongoDB order document to a clean DTO for client tracking UI
 */
function mapOrderToDto(o, canteenNameMap = {}) {
  if (!o) return null;
  const itemsSummary = (o.items || []).map(i => `${i.name} x${i.quantity}`).join(', ');
  const token = o.tokenNumber || (o.orderId && o.orderId.length >= 3 ? o.orderId.slice(-3) : '001');
  const resolvedCanteenName = o.pickupCanteenName || o.canteenName || canteenNameMap[o.canteenId] || o.canteenId || 'Campus Canteen';
  return {
    orderId: o.orderId || '',
    tokenNumber: token,
    canteenId: o.canteenId || '',
    canteenName: resolvedCanteenName,
    status: (o.status || 'NEW').toUpperCase().trim(),
    paymentStatus: o.paymentStatus || 'PAID',
    totalAmount: typeof o.totalAmount === 'number' ? o.totalAmount : parseFloat(o.totalAmount || 0),
    orderDate: o.orderDate || o.orderPlacedAtLocal || (o.orderPlacedAt ? new Date(o.orderPlacedAt).toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' }) : 'Today'),
    estimatedReadyTime: o.estimatedReadyTime || o.estimatedCompletionTime || (o.estimatedPrepMinutes ? `${o.estimatedPrepMinutes} mins` : '5-10 mins'),
    estimatedPrepMinutes: o.estimatedPrepMinutes || null,
    pickupLocation: o.pickupLocation || o.pickupCounter || 'Counter 1',
    itemsSummary,
    items: (o.items || []).map(i => ({
      itemId: i.itemId || '',
      name: i.name || '',
      quantity: i.quantity || 1,
      price: i.price || 0,
    })),
    statusExplanation: getStatusHumanDescription(o.status, o.orderId, token),
    timeline: buildOrderTimeline(o),
  };
}

/**
 * Builds a verified context package based on the authenticated student's query.
 * 
 * @param {Object} params
 * @param {string} params.studentId - Authenticated student ID (uid, registration number, or email)
 * @param {string} [params.studentEmail] - Student's email if available
 * @param {string} [params.registrationNumber] - Student's campus registration number
 * @param {string} [params.studentName] - Student's display name
 * @param {string} params.message - Raw text query from student
 * @param {string} [params.selectedCanteenId] - Optional currently selected canteen
 * @returns {Promise<{contextText: string, recommendedItems: Array, activeOrders: Array, trackedOrder: Object|null, greetingData: Object}>}
 */
async function buildAiContext({
  studentId,
  studentEmail = '',
  registrationNumber = '',
  studentName = '',
  message = '',
  selectedCanteenId = '',
  conversationHistory = [],
  isAuthenticated = true,
}) {
  const normalizedQuery = message.toLowerCase().trim();
  const contextParts = [];
  let recommendedItems = [];
  let activeOrders = [];
  let trackedOrder = null;

  const nowUtc = new Date();
  const istOffsetMs = 5.5 * 60 * 60 * 1000;
  const istNow = new Date(nowUtc.getTime() + istOffsetMs);
  const istHours = istNow.getUTCHours();

  let timeOfDay = 'day';
  let timeGreeting = 'Hello';
  if (istHours >= 4 && istHours < 12) {
    timeOfDay = 'morning';
    timeGreeting = 'Good morning';
  } else if (istHours >= 12 && istHours < 17) {
    timeOfDay = 'afternoon';
    timeGreeting = 'Good afternoon';
  } else {
    timeOfDay = 'evening';
    timeGreeting = 'Good evening';
  }

  const isGreeting = /^(hi|hello|hey|good\s+morning|good\s+afternoon|good\s+evening|gm|morning|evening|afternoon|howdy|sup|what'?s\s+up|namaste)\b/i.test(normalizedQuery);

  const userQueryConditions = [];
  if (studentId && studentId !== 'guest_student') {
    userQueryConditions.push({ uid: studentId });
    userQueryConditions.push({ registrationNumber: studentId });
    userQueryConditions.push({ email: studentId.toLowerCase() });
  }
  if (registrationNumber) {
    userQueryConditions.push({ registrationNumber: registrationNumber });
    userQueryConditions.push({ uid: registrationNumber });
  }
  if (studentEmail) {
    userQueryConditions.push({ email: studentEmail.toLowerCase() });
  }

  let student = null;
  if (userQueryConditions.length > 0) {
    student = await User.findOne({ $or: userQueryConditions }).lean();
  }

  const effectiveName = student?.name || studentName || 'Student';
  const firstName = effectiveName.trim().split(' ')[0].replace(/^./, c => c.toUpperCase());

  const uniqueIdentities = await resolveStudentIdentities({
    studentId,
    studentEmail,
    registrationNumber,
  });

  contextParts.push(`AUTHENTICATED STUDENT PROFILE:
- Full Name: ${effectiveName}
- First Name: ${firstName}
- Local Time of Day: ${timeOfDay} (Local Greeting: "${timeGreeting}")
- Selected Canteen ID: ${selectedCanteenId || 'None selected yet'}
- Authenticated: ${Boolean(isAuthenticated && studentId && studentId !== 'guest_student')}`);

  if (isGreeting) {
    contextParts.push(`GREETING INSTRUCTION:
- Student has sent a greeting ("${message.trim()}").
- Greet the student warmly using their first name "${firstName}" and "${timeGreeting}".
- Avoid repeating greetings on follow-up questions.`);
  }

  const intent = classifyIntent(message, conversationHistory);
  const shouldLoadActiveOrders = intent === INTENTS.ORDER_TRACKING;

  const orderIdMatch = message.match(/(?:order\s*(?:number\s*|no\.?\s*|#\s*)?|#)\s*([A-Za-z0-9_-]{3,24})/i) ||
                       message.match(/\b(QB[0-9]{3,8}|ORD-[0-9]{3,14}(?:-[0-9]{3,6})?)\b/i);
  const requestedOrderId = (orderIdMatch && !['order', 'orders', 'status', 'maggi', 'food', 'coffee', 'tea', 'chai'].includes(orderIdMatch[1].toLowerCase()))
    ? orderIdMatch[1].toUpperCase()
    : null;

  contextParts.push(`DETECTED INTENT: ${intent}`);

  let orderQueryError = false;
  const dbPromises = [
    getCachedCanteens(),
  ];

  if (shouldLoadActiveOrders && uniqueIdentities.length > 0) {
    dbPromises.push(
      Order.find({
        ...buildOrderOwnershipFilter(uniqueIdentities),
        status: { $nin: TERMINAL_STATUSES },
      })
        .sort({ createdAt: -1, orderPlacedAt: -1 })
        .limit(10)
        .lean()
        .catch(err => {
          orderQueryError = true;
          console.error(`[AiContextService] Active orders query failed for student=${studentId}: ${err.message}`);
          return [];
        })
    );
  } else {
    dbPromises.push(Promise.resolve([]));
  }

  if (shouldLoadActiveOrders && requestedOrderId) {
    dbPromises.push(
      Order.findOne({
        $or: [
          { orderId: requestedOrderId },
          { orderId: new RegExp(`^${requestedOrderId}$`, 'i') },
          { tokenNumber: requestedOrderId },
        ]
      })
        .lean()
        .catch(err => {
          orderQueryError = true;
          console.error(`[AiContextService] Specific order query failed for orderId=${requestedOrderId}: ${err.message}`);
          return null;
        })
    );
  } else {
    dbPromises.push(Promise.resolve(null));
  }

  const authStudentObj = {
    studentId,
    studentEmail,
    registrationNumber,
    studentName: effectiveName,
    isAuthenticated: isAuthenticated && studentId && studentId !== 'guest_student',
  };

  dbPromises.push(getStudentMemory(authStudentObj));
  dbPromises.push(
    uniqueIdentities.length > 0
      ? Cart.findOne({ studentId: { $in: uniqueIdentities } }).lean().catch(() => null)
      : Promise.resolve(null)
  );

  const [allCanteens, activeDbOrders, specificOrder, studentMemory, currentCart] = await Promise.all(dbPromises);
  const canteenNameMap = {};
  (allCanteens || []).forEach(c => { canteenNameMap[c.id] = c.name; });

  const orderingContext = uniqueIdentities.length > 0
    ? await computeOrderingContext(uniqueIdentities, allCanteens)
    : null;

  if (studentMemory || (orderingContext && orderingContext.totalOrdersPlaced > 0)) {
    const memLines = [];
    const prefs = studentMemory?.preferences || {};
    if (prefs.dietary && prefs.dietary !== 'unknown') memLines.push(`- Dietary Preference: ${prefs.dietary}`);
    if (prefs.spiceLevel && prefs.spiceLevel !== 'unknown') memLines.push(`- Spice Preference: ${prefs.spiceLevel}`);
    if (prefs.dislikedItems?.length) memLines.push(`- Dislikes / Avoids: ${prefs.dislikedItems.join(', ')}`);
    if (prefs.preferredCanteenName) memLines.push(`- Preferred Canteen: ${prefs.preferredCanteenName}`);
    if (prefs.explicitNotes?.length) memLines.push(`- Remembered Notes: ${prefs.explicitNotes.join('; ')}`);
    if (studentMemory?.interactionHistory?.discussedItems?.length) {
      memLines.push(`- Recently Discussed Items: ${studentMemory.interactionHistory.discussedItems.join(', ')}`);
    }
    if (studentMemory?.interactionHistory?.conversationSummary) {
      memLines.push(`- Past Conversation Summary: ${studentMemory.interactionHistory.conversationSummary}`);
    }
    if (orderingContext) {
      memLines.push(`- Total Orders Placed (Real DB): ${orderingContext.totalOrdersPlaced}`);
      if (orderingContext.frequentlyOrderedItems?.length) {
        memLines.push(`- Frequently Ordered Items: ${orderingContext.frequentlyOrderedItems.map(i => `${i.name} (${i.count}x)`).join(', ')}`);
      }
      if (orderingContext.preferredCanteen) {
        memLines.push(`- Most Ordered Canteen: ${orderingContext.preferredCanteen.canteenName} (${orderingContext.preferredCanteen.count} orders)`);
      }
    }
    if (memLines.length > 0) {
      contextParts.push(`\nPERSONALIZED USER MEMORY & ORDERING CONTEXT:\n${memLines.join('\n')}\n---`);
    }
  }

  if (specificOrder) {
    const isOwner = uniqueIdentities.length === 0 || uniqueIdentities.some(id =>
      id.toLowerCase() === (specificOrder.studentId || '').toLowerCase()
    );

    if (!isOwner) {
      contextParts.push(`\nSECURITY NOTICE: The student requested order #${requestedOrderId}, but this order belongs to another account. ACCESS DENIED. Inform the student clearly that you can only view orders placed by their own account.`);
    } else {
      trackedOrder = mapOrderToDto(specificOrder);
      const statusExplanation = getStatusHumanDescription(specificOrder.status, specificOrder.orderId, specificOrder.tokenNumber || '001');
      contextParts.push(`\nREQUESTED ORDER DETAILS (#${specificOrder.orderId}):
- Order ID: ${specificOrder.orderId}
- Canteen: ${specificOrder.pickupCanteenName || specificOrder.canteenId}
- Current Status: ${specificOrder.status}
- Status Explanation: ${statusExplanation}
- Payment Status: ${specificOrder.paymentStatus || 'PAID'}
- Items: ${(specificOrder.items || []).map(i => `${i.name} (Qty: ${i.quantity}, ₹${i.price})`).join(', ')}
- Total Amount: ₹${specificOrder.totalAmount}
- Estimated Ready Time: ${specificOrder.estimatedReadyTime || specificOrder.estimatedCompletionTime || 'In preparation'}
- Pickup Location: ${specificOrder.pickupLocation || specificOrder.pickupCounter || 'Counter 1'}`);
    }
  } else if (requestedOrderId) {
    contextParts.push(`\nREQUESTED ORDER DETAILS (#${requestedOrderId}):
- Note: Order ID #${requestedOrderId} was not found in the system for this student.`);
  }

  activeOrders = shouldLoadActiveOrders ? (activeDbOrders || []).map(o => mapOrderToDto(o, canteenNameMap)) : [];

  if (shouldLoadActiveOrders) {
    console.info(`[AiContextService] Order tracking context: student=${studentId || 'guest'}, identities=${uniqueIdentities.length}, activeCount=${activeOrders.length}, dbError=${orderQueryError}`);
  }

  if (!trackedOrder && shouldLoadActiveOrders) {
    if (activeOrders.length === 1) {
      trackedOrder = activeOrders[0];
    } else if (activeOrders.length > 1) {
      if (/\b(second|2nd|order\s*2)\b/i.test(normalizedQuery)) {
        trackedOrder = activeOrders[1] || activeOrders[0];
      } else if (/\b(first|1st|order\s*1)\b/i.test(normalizedQuery)) {
        trackedOrder = activeOrders[0];
      } else if (Array.isArray(conversationHistory) && conversationHistory.length > 0) {
        const lastAssistant = [...conversationHistory].reverse().find(m => m && m.role !== 'user' && m.content);
        if (lastAssistant) {
          const idInPrev = lastAssistant.content.match(/#?(ORD-[A-Za-z0-9_-]+|QB[0-9]+)/i);
          if (idInPrev && idInPrev[1]) {
            trackedOrder = activeOrders.find(o => o.orderId.toUpperCase() === idInPrev[1].toUpperCase()) || null;
          }
        }
      }
    }
  }

  if (shouldLoadActiveOrders) {
    if (orderQueryError) {
      contextParts.push(`\nACTIVE ORDERS FOR THIS STUDENT:
ERROR: Database query failed while retrieving active orders. Inform the student that the order tracking service is temporarily unavailable and DO NOT say they have no active orders.
---`);
    } else if (activeOrders.length > 0) {
      const activeListText = activeOrders.map(o => {
        return `• Order ID: #${o.orderId} | Canteen: ${o.canteenName} | Status: ${o.status} | Payment: ${o.paymentStatus} | Token: #${o.tokenNumber} | Items: ${o.itemsSummary} | Total: ₹${o.totalAmount} | Placed: ${o.orderDate}`;
      }).join('\n');

      contextParts.push(`\nACTIVE ORDERS FOR THIS STUDENT (${activeOrders.length} active):
${activeListText}
---`);
    } else {
      contextParts.push(`\nACTIVE ORDERS FOR THIS STUDENT:
None currently in progress.
---`);
    }
  }

  if (currentCart && Array.isArray(currentCart.items) && currentCart.items.length > 0) {
    const cartCanteen = canteenNameMap[currentCart.canteenId] || currentCart.canteenId || 'Selected Canteen';
    const cartItemsStr = currentCart.items.map(i => `${i.name} x${i.quantity} (₹${i.price})`).join(', ');
    contextParts.push(`\nCURRENT CART (${cartCanteen}):
- Items: ${cartItemsStr}
- Items Subtotal: ₹${currentCart.subtotal || 0}
---`);
  }

  if (allCanteens && allCanteens.length > 0) {
    const canteensList = allCanteens.map(c => {
      const status = c.isOpen !== false ? 'OPEN' : `CLOSED (${c.closeReason || 'Closed'})`;
      return `• ${c.name} (ID: ${c.id}) - ${status} | Location: ${c.location || c.block || 'Campus'}`;
    }).join('\n');
    contextParts.push(`\nAVAILABLE CANTEENS:
${canteensList}
---`);
  }

  return {
    intent,
    orderQueryError,
    contextText: contextParts.join('\n'),
    recommendedItems,
    activeOrders,
    trackedOrder,
    allCanteens,
    orderingContext,
    studentMemory,
    greetingData: {
      isGreeting,
      timeGreeting,
      timeOfDay,
      firstName,
      studentName: effectiveName,
    },
  };
}

module.exports = {
  buildAiContext,
  mapOrderToDto,
  getStatusHumanDescription,
  getCachedCanteens,
  getCachedPopularItems,
};
