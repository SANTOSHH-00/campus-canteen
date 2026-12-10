/**
 * AI Tools Service for QuickBite – MunchMate
 * Implements Gemini Function Calling / Tool Execution.
 * 
 * Strict Security Architecture:
 * 1. Only allowlisted tools can be executed.
 * 2. All student-specific tools strictly use authenticated student context from JWT.
 * 3. Never trust student IDs, roles, or prices supplied by Gemini or client messages.
 * 4. Execute direct Mongoose queries against the existing MongoDB database.
 * 5. Gemini NEVER connects directly to MongoDB.
 */

const Order = require('../models/Order');
const Canteen = require('../models/Canteen');
const Item = require('../models/Item');
const User = require('../models/User');
const Review = require('../models/Review');
const Cart = require('../models/Cart');
const aiMemoryService = require('./aiMemoryService');

// Terminal order statuses (Orders in these statuses are completed/finalized and no longer active)
const TERMINAL_STATUSES = [
  'COMPLETED', 'PICKED_UP', 'COLLECTED', 'CANCELLED', 'REJECTED',
  'completed', 'picked_up', 'collected', 'cancelled', 'rejected',
  'Completed', 'Picked Up', 'Collected', 'Cancelled', 'Rejected'
];

/**
 * Gemini v1beta function declarations
 */
const TOOL_DECLARATIONS = [
  {
    name: 'get_order_status_summary',
    description: 'Get a structured, compact summary of all active orders for the authenticated student. Helps determine if the student has 0 active orders, 1 active order, or multiple active orders, providing concise details for each.',
    parameters: {
      type: 'OBJECT',
      properties: {},
    },
  },
  {
    name: 'get_my_orders',
    description: "Retrieve the authenticated student's orders from MongoDB. Returns active orders currently being prepared/waiting/ready or past order history.",
    parameters: {
      type: 'OBJECT',
      properties: {
        activeOnly: {
          type: 'BOOLEAN',
          description: 'If true, returns only active in-progress orders (waiting, preparing, ready). If false, returns recent order history. Default is false.',
        },
        limit: {
          type: 'NUMBER',
          description: 'Maximum number of orders to return (1-10, default is 5).',
        },
      },
    },
  },
  {
    name: 'get_order_tracking',
    description: 'Retrieve detailed live tracking information, verified lifecycle timeline, and token for a specific order belonging to the student.',
    parameters: {
      type: 'OBJECT',
      properties: {
        orderId: {
          type: 'STRING',
          description: 'The specific QuickBite order ID to track (e.g. "ORD-123456").',
        },
      },
      required: ['orderId'],
    },
  },
  {
    name: 'get_menu_items',
    description: 'Retrieve actual food items from the selected canteen. Use to answer questions about available food, prices, dish descriptions, categories, preparation time, and ratings.',
    parameters: {
      type: 'OBJECT',
      properties: {
        canteenId: {
          type: 'STRING',
          description: 'Canteen identifier to fetch menu for (e.g. "canteen_33", "canteen_34", "canteen_38").',
        },
        query: {
          type: 'STRING',
          description: 'Optional search term to filter dishes by name or ingredients (e.g. "paneer", "dosa", "tea").',
        },
        category: {
          type: 'STRING',
          description: 'Optional category filter (e.g. "QUICK_ORDER", "MEALS", "BEVERAGES", "SNACKS").',
        },
        availableOnly: {
          type: 'BOOLEAN',
          description: 'Whether to return only currently available items. Default is true.',
        },
      },
      required: ['canteenId'],
    },
  },
  {
    name: 'get_canteen_details',
    description: 'Retrieve authoritative information about a canteen including name, block location, open/closed status, operating hours, and floor.',
    parameters: {
      type: 'OBJECT',
      properties: {
        canteenId: {
          type: 'STRING',
          description: 'Canteen identifier (e.g. "canteen_33", "canteen_34", "canteen_38").',
        },
      },
      required: ['canteenId'],
    },
  },
  {
    name: 'get_cart_details',
    description: "Retrieve the authenticated student's current cart items, verified item prices from database, subtotal, and total amount.",
    parameters: {
      type: 'OBJECT',
      properties: {},
    },
  },
  {
    name: 'get_food_reviews',
    description: 'Retrieve genuine customer reviews, comments, and ratings for a food item or canteen.',
    parameters: {
      type: 'OBJECT',
      properties: {
        itemId: {
          type: 'STRING',
          description: 'The food item ID to retrieve reviews for.',
        },
        canteenId: {
          type: 'STRING',
          description: 'Optional canteen ID to retrieve canteen-level reviews.',
        },
        limit: {
          type: 'NUMBER',
          description: 'Maximum reviews to return (default 5).',
        },
      },
    },
  },
  {
    name: 'search_food_item',
    description: 'Search for a specific food item or dish by name across campus canteens to verify its real-time availability, exact price, preparation time, and which canteen serves it. Crucial for answering queries like "Are pancakes available?", "Do you have dosa?", "What is the price of burger?".',
    parameters: {
      type: 'OBJECT',
      properties: {
        dishName: {
          type: 'STRING',
          description: 'The specific name of the food item or dish to look up (e.g. "pancakes", "masala dosa", "chole bhature", "cold coffee").',
        },
        canteenId: {
          type: 'STRING',
          description: 'Optional canteen ID to prioritize searching in (e.g. "canteen_33"). If omitted or not found in this canteen, the search automatically checks all other campus canteens.',
        },
      },
      required: ['dishName'],
    },
  },
  {
    name: 'get_favourite_items',
    description: "Retrieve the authenticated student's saved favourite food items from MongoDB, along with their live prices and availability status.",
    parameters: {
      type: 'OBJECT',
      properties: {
        limit: {
          type: 'NUMBER',
          description: 'Maximum favourite items to return (default 10).',
        },
      },
    },
  },
  {
    name: 'get_recent_orders',
    description: "Retrieve the authenticated student's recent past food orders, total order count, and order history from MongoDB. Supports filtering by today or yesterday.",
    parameters: {
      type: 'OBJECT',
      properties: {
        limit: {
          type: 'NUMBER',
          description: 'Maximum past orders to return (1-10, default 5).',
        },
        dateFilter: {
          type: 'STRING',
          description: 'Optional date filter: "today", "yesterday", or "all" (default "all").',
        },
      },
    },
  },
  {
    name: 'get_food_item_details',
    description: 'Retrieve full details for a specific food item by itemId or dishName, including description, ingredients, customization options, addons, price, prep time, and availability.',
    parameters: {
      type: 'OBJECT',
      properties: {
        itemId: {
          type: 'STRING',
          description: 'The food item ID or dish name to inspect.',
        },
      },
      required: ['itemId'],
    },
  },
  {
    name: 'get_user_preferences',
    description: "Retrieve the authenticated student's remembered preferences (dietary, spice level, disliked items, preferred canteen) and real ordering habits.",
    parameters: {
      type: 'OBJECT',
      properties: {},
    },
  },
  {
    name: 'save_user_preference',
    description: "Save or update an explicit food preference shared by the authenticated student (e.g., vegetarian, no spicy food, disliked ingredient, preferred canteen).",
    parameters: {
      type: 'OBJECT',
      properties: {
        dietary: {
          type: 'STRING',
          description: 'Optional dietary preference: "veg", "non-veg", "eggetarian".',
        },
        spiceLevel: {
          type: 'STRING',
          description: 'Optional spice preference: "no-spicy", "mild", "medium", "spicy".',
        },
        dislikedItem: {
          type: 'STRING',
          description: 'Optional food or ingredient the student dislikes or avoids.',
        },
        note: {
          type: 'STRING',
          description: 'Optional concise preference note (never store passwords, OTPs, or payment details).',
        },
      },
    },
  },
  {
    name: 'get_user_profile',
    description: "Retrieve the authenticated student's profile details (name, email, registration number, department, course).",
    parameters: {
      type: 'OBJECT',
      properties: {},
    },
  },
  {
    name: 'get_available_canteens',
    description: 'Retrieve all campus canteens with their live open/closed status, timings, block location, packaging charge, and tax rate.',
    parameters: {
      type: 'OBJECT',
      properties: {},
    },
  },
  {
    name: 'get_popular_items',
    description: 'Retrieve genuinely popular food items computed from actual QuickBite order history and recent trends. Never invents items if order data is insufficient.',
    parameters: {
      type: 'OBJECT',
      properties: {
        canteenId: {
          type: 'STRING',
          description: 'Optional canteen ID to filter popularity (e.g. "canteen_33", "canteen_34").',
        },
        period: {
          type: 'STRING',
          description: 'Time period for popularity: "today", "week", or "all" (default "today").',
        },
        limit: {
          type: 'NUMBER',
          description: 'Maximum items to return (default 6).',
        },
      },
    },
  },
  {
    name: 'get_personalized_recommendations',
    description: 'Generate personalized food recommendations using the student\'s memory/preferences, order history, favourites, time of day, budget, and live menu availability.',
    parameters: {
      type: 'OBJECT',
      properties: {
        canteenId: {
          type: 'STRING',
          description: 'Optional canteen ID to filter recommendations.',
        },
        maxPrice: {
          type: 'NUMBER',
          description: 'Optional maximum price budget in Rupees (e.g. 50, 100).',
        },
        dietary: {
          type: 'STRING',
          description: 'Optional dietary filter (e.g. "veg", "non-veg").',
        },
        excludePrevious: {
          type: 'BOOLEAN',
          description: 'Set true when student asks to "suggest something new" so previously ordered dishes are deprioritized.',
        },
        mood: {
          type: 'STRING',
          description: 'Optional craving or meal context (e.g. "breakfast", "snack", "spicy", "sweet", "quick", "healthy").',
        },
      },
    },
  },
  {
    name: 'manage_cart',
    description: "Safely perform actions on the authenticated student's cart (add dish, update quantity, remove dish, clear cart). Uses authoritative MongoDB prices and checks live availability.",
    parameters: {
      type: 'OBJECT',
      properties: {
        action: {
          type: 'STRING',
          description: 'The cart operation: "add", "update", "remove", or "clear".',
        },
        dishNameOrId: {
          type: 'STRING',
          description: 'Name or ID of the food item to add, update, or remove (e.g. "Masala Maggi", "item_123").',
        },
        quantity: {
          type: 'NUMBER',
          description: 'Quantity to add or set (default 1). For "update", sets the exact quantity (0 removes it).',
        },
        canteenId: {
          type: 'STRING',
          description: 'Optional canteen ID to disambiguate items with similar names.',
        },
      },
      required: ['action'],
    },
  },
  {
    name: 'initiate_checkout',
    description: 'Validate the current cart against live menu availability and canteen status, compute authoritative subtotal, packaging charge, GST tax, and total, and prepare an interactive Order Summary card for user confirmation. Never creates an order before confirmation.',
    parameters: {
      type: 'OBJECT',
      properties: {
        fulfillmentType: {
          type: 'STRING',
          description: 'Order fulfillment type: "TAKEAWAY" or "DINE_IN" (default "TAKEAWAY").',
        },
        pickupTime: {
          type: 'STRING',
          description: 'Optional pickup time preference (e.g. "ASAP", "1:30 PM").',
        },
      },
    },
  },
];

/**
 * Escapes regex special characters to prevent ReDoS
 */
function escapeRegex(str) {
  return String(str || '').replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

/**
 * Human-readable order lifecycle description
 */
function getStatusExplanation(status, orderId, tokenNumber) {
  const s = String(status || '').toUpperCase().trim();
  if (['NEW', 'WAITING', 'PLACED', 'PENDING'].includes(s)) {
    return `Order #${orderId} is placed and waiting for the canteen to accept it.`;
  }
  if (['CONFIRMED', 'ACCEPTED'].includes(s)) {
    return `Order #${orderId} has been accepted and is queued for preparation.`;
  }
  if (['PREPARING'].includes(s)) {
    return `Order #${orderId} is currently being prepared in the kitchen.`;
  }
  if (['READY', 'READY_FOR_PICKUP'].includes(s)) {
    return `Order #${orderId} is ready for pickup! Show token #${tokenNumber || '---'} at the counter.`;
  }
  if (['COMPLETED', 'PICKED_UP', 'COLLECTED'].includes(s)) {
    return `Order #${orderId} was completed and picked up.`;
  }
  if (['CANCELLED', 'REJECTED'].includes(s)) {
    return `Order #${orderId} was cancelled.`;
  }
  return `Order #${orderId} status is ${status}.`;
}

/**
 * Builds an authoritative, evidence-based status timeline.
 * Does NOT invent timestamps or preparation times.
 */
function buildOrderTimeline(order) {
  if (!order) return null;
  const currentStatus = String(order.status || '').toUpperCase().trim();

  // Cancelled or rejected orders
  if (['CANCELLED', 'REJECTED'].includes(currentStatus)) {
    return {
      isCancelled: true,
      currentStep: 'Cancelled',
      status: currentStatus,
      cancelledAt: order.cancelledAtLocal || (order.cancelledAt ? new Date(order.cancelledAt).toLocaleTimeString('en-IN') : null),
      steps: [
        {
          name: 'Order Placed',
          stepKey: 'PLACED',
          state: 'COMPLETED',
          timestamp: order.orderPlacedAtLocal || order.orderTime || (order.createdAt ? new Date(order.createdAt).toLocaleTimeString('en-IN') : null),
        },
        {
          name: 'Order Cancelled',
          stepKey: 'CANCELLED',
          state: 'CURRENT',
          timestamp: order.cancelledAtLocal || null,
        },
      ],
    };
  }

  const historyMap = new Map();
  if (Array.isArray(order.statusHistory)) {
    for (const entry of order.statusHistory) {
      if (entry && entry.status) {
        const k = String(entry.status).toUpperCase().trim();
        const ts = entry.timestampLocal || (entry.timestamp ? new Date(entry.timestamp).toLocaleTimeString('en-IN') : null);
        if (ts) historyMap.set(k, ts);
      }
    }
  }

  // 1: PLACED / NEW / WAITING
  // 2: ACCEPTED / CONFIRMED
  // 3: PREPARING
  // 4: READY
  // 5: COMPLETED / PICKED_UP
  const getLevel = (st) => {
    switch (st) {
      case 'NEW':
      case 'WAITING':
      case 'PLACED':
      case 'PENDING':
        return 1;
      case 'CONFIRMED':
      case 'ACCEPTED':
        return 2;
      case 'PREPARING':
        return 3;
      case 'READY':
      case 'READY_FOR_PICKUP':
        return 4;
      case 'COMPLETED':
      case 'PICKED_UP':
      case 'COLLECTED':
        return 5;
      default:
        return 1;
    }
  };

  const currentLevel = getLevel(currentStatus);

  const stepsConfig = [
    {
      key: 'PLACED',
      name: 'Order Placed',
      level: 1,
      explicitTs: order.orderPlacedAtLocal || order.orderTime || (order.createdAt ? new Date(order.createdAt).toLocaleTimeString('en-IN') : null),
    },
    {
      key: 'ACCEPTED',
      name: 'Order Accepted',
      level: 2,
      explicitTs: order.confirmedAtLocal || historyMap.get('ACCEPTED') || historyMap.get('CONFIRMED') || null,
    },
    {
      key: 'PREPARING',
      name: 'Preparing in Kitchen',
      level: 3,
      explicitTs: order.preparingAtLocal || historyMap.get('PREPARING') || null,
    },
    {
      key: 'READY',
      name: 'Ready for Pickup',
      level: 4,
      explicitTs: order.readyAtLocal || historyMap.get('READY') || historyMap.get('READY_FOR_PICKUP') || null,
    },
    {
      key: 'COMPLETED',
      name: 'Picked Up / Completed',
      level: 5,
      explicitTs: order.completedAtLocal || order.pickedUpAtLocal || historyMap.get('COMPLETED') || historyMap.get('PICKED_UP') || null,
    },
  ];

  const steps = stepsConfig.map(s => {
    let state = 'PENDING';
    if (s.level < currentLevel) {
      state = 'COMPLETED';
    } else if (s.level === currentLevel) {
      state = 'CURRENT';
    } else {
      state = 'PENDING';
    }
    return {
      stepKey: s.key,
      name: s.name,
      state,
      timestamp: (state === 'COMPLETED' || state === 'CURRENT') ? s.explicitTs : null,
    };
  });

  return {
    isCancelled: false,
    currentStep: stepsConfig.find(s => s.level === currentLevel)?.name || currentStatus,
    currentStatus,
    steps,
  };
}

function addIdentityVariants(set, val) {
  if (!val) return;
  const s = String(val).trim();
  if (!s || s === 'guest_student' || s === 'student_guest') return;
  set.add(s);
  set.add(s.toLowerCase());
  set.add(s.toUpperCase());
}

/**
 * Resolves all identifier aliases for a student to ensure complete query coverage
 */
async function resolveStudentIdentities(authenticatedStudent) {
  const identities = new Set();
  if (!authenticatedStudent) return [];

  addIdentityVariants(identities, authenticatedStudent.studentId);
  addIdentityVariants(identities, authenticatedStudent.studentEmail);
  addIdentityVariants(identities, authenticatedStudent.registrationNumber);

  try {
    const orConditions = [];
    if (authenticatedStudent.studentId) {
      const sid = String(authenticatedStudent.studentId).trim();
      orConditions.push({ uid: sid });
      orConditions.push({ registrationNumber: sid });
      orConditions.push({ registrationNumber: new RegExp('^' + escapeRegex(sid) + '$', 'i') });
      orConditions.push({ email: sid.toLowerCase() });
    }
    if (authenticatedStudent.studentEmail) {
      orConditions.push({ email: String(authenticatedStudent.studentEmail).toLowerCase().trim() });
    }
    if (authenticatedStudent.registrationNumber) {
      const reg = String(authenticatedStudent.registrationNumber).trim();
      orConditions.push({ registrationNumber: reg });
      orConditions.push({ registrationNumber: new RegExp('^' + escapeRegex(reg) + '$', 'i') });
    }

    const userDoc = orConditions.length > 0 ? await User.findOne({ $or: orConditions }).lean() : null;

    if (userDoc) {
      addIdentityVariants(identities, userDoc.uid);
      addIdentityVariants(identities, userDoc.email);
      addIdentityVariants(identities, userDoc.registrationNumber);
      if (userDoc._id) identities.add(String(userDoc._id));
    }
  } catch (err) {
  }

  return Array.from(identities).filter(Boolean);
}

function buildOrderOwnershipFilter(identities) {
  return {
    $or: [
      { studentId: { $in: identities } },
      { studentRollNumber: { $in: identities } },
    ],
  };
}

// TOOL IMPLEMENTATIONS

/**
 * Tool: get_order_status_summary
 * Distinguishes cleanly between:
 *  - NO_ACTIVE_ORDERS
 *  - SINGLE_ACTIVE_ORDER
 *  - MULTIPLE_ACTIVE_ORDERS
 */
async function executeGetOrderStatusSummary(args = {}, authenticatedStudent = {}) {
  if (!authenticatedStudent || !authenticatedStudent.isAuthenticated || !authenticatedStudent.studentId || authenticatedStudent.studentId === 'guest_student') {
    return {
      success: false,
      authenticated: false,
      scenario: 'UNAUTHENTICATED',
      error: 'Please log in to your student account to check your active orders.',
    };
  }

  const identities = await resolveStudentIdentities(authenticatedStudent);
  if (identities.length === 0) {
    console.info(`[AiToolsService] get_order_status_summary: student=${authenticatedStudent.studentId}, identities=0, status=NO_IDENTITIES`);
    return {
      success: true,
      authenticated: true,
      scenario: 'NO_ACTIVE_ORDERS',
      count: 0,
      orders: [],
      message: 'You currently have no active orders.',
    };
  }

  let activeOrders = [];
  let allCanteens = [];
  try {
    [activeOrders, allCanteens] = await Promise.all([
      Order.find({
        ...buildOrderOwnershipFilter(identities),
        status: { $nin: TERMINAL_STATUSES },
      })
        .sort({ createdAt: -1, orderPlacedAt: -1 })
        .limit(10)
        .lean(),
      Canteen.find({}).lean().catch(() => []),
    ]);
  } catch (err) {
    console.error(`[AiToolsService] get_order_status_summary DB error for student=${authenticatedStudent.studentId}: ${err.message}`);
    return {
      success: false,
      dbError: true,
      serviceUnavailable: true,
      error: 'Order tracking service is temporarily unavailable due to a database error. Please try again shortly.',
    };
  }
  const canteenNameMap = new Map((allCanteens || []).map(c => [c.id, c.name]));
  console.info(`[AiToolsService] get_order_status_summary: student=${authenticatedStudent.studentId}, identities=${identities.length}, activeCount=${activeOrders.length}`);

  if (activeOrders.length === 0) {
    const pastOrders = await Order.find(buildOrderOwnershipFilter(identities))
      .sort({ createdAt: -1, orderPlacedAt: -1 })
      .limit(3)
      .lean()
      .catch(() => []);
    const latest = pastOrders[0];
    const latestCanteen = latest
      ? (latest.pickupCanteenName || canteenNameMap.get(latest.canteenId) || latest.canteenId)
      : '';
    const latestItems = latest
      ? (latest.items || []).map(it => `${it.name} x${it.quantity || 1}`).join(', ')
      : '';
    const latestDate = latest
      ? (latest.orderPlacedAtLocal || [latest.orderDate, latest.orderTime].filter(Boolean).join(', ') || '')
      : '';
    return {
      success: true,
      authenticated: true,
      scenario: 'NO_ACTIVE_ORDERS',
      count: 0,
      hasPastOrders: pastOrders.length > 0,
      latestPastOrder: latest ? {
        orderId: latest.orderId,
        tokenNumber: latest.tokenNumber || (latest.orderId ? latest.orderId.slice(-3) : ''),
        canteenName: latestCanteen,
        status: latest.status,
        totalAmount: latest.totalAmount,
        orderDate: latestDate,
        itemsSummary: latestItems,
      } : null,
      orders: [],
      message: latest
        ? `You don't have any active orders in progress right now. Your latest order (#${latest.orderId}${latestItems ? `, ${latestItems}` : ''} from ${latestCanteen}) is marked as ${latest.status}${latestDate ? ` (${latestDate})` : ''}.`
        : "You don't have any active orders at the moment. Would you like me to recommend popular dishes or check what's cooking at your canteen?",
    };
  }

  if (activeOrders.length === 1) {
    const o = activeOrders[0];
    const token = o.tokenNumber || (o.orderId ? o.orderId.slice(-3) : '---');
    const cName = o.pickupCanteenName || canteenNameMap.get(o.canteenId) || o.canteenId;
    const oDate = o.orderPlacedAtLocal || [o.orderDate, o.orderTime].filter(Boolean).join(', ') || (o.createdAt ? new Date(o.createdAt).toLocaleString('en-IN') : 'Today');
    const itemsList = (o.items || []).map(it => `${it.name} x${it.quantity || 1}`);
    return {
      success: true,
      authenticated: true,
      scenario: 'SINGLE_ACTIVE_ORDER',
      count: 1,
      order: {
        orderId: o.orderId,
        tokenNumber: token,
        canteenName: cName,
        canteenId: o.canteenId,
        status: o.status,
        statusExplanation: getStatusExplanation(o.status, o.orderId, token),
        totalAmount: o.totalAmount,
        totalFormatted: `₹${o.totalAmount}`,
        paymentStatus: o.paymentStatus || 'PENDING',
        orderDate: oDate,
        itemsSummary: itemsList.join(', '),
        items: (o.items || []).map(it => ({
          itemId: it.itemId || '',
          name: it.name,
          quantity: it.quantity || 1,
          price: it.price || 0,
        })),
        itemCount: (o.items || []).reduce((acc, it) => acc + (it.quantity || 1), 0),
        customerPickupTime: o.customerPickupTime || 'ASAP',
        estimatedReadyTime: o.estimatedReadyTime || (o.estimatedPrepMinutes ? `${o.estimatedPrepMinutes} mins` : 'In preparation'),
        estimatedPrepMinutes: o.estimatedPrepMinutes || null,
        pickupLocation: o.pickupLocation || o.pickupCounter || 'Counter 1',
        timeline: buildOrderTimeline(o),
      },
    };
  }

  return {
    success: true,
    authenticated: true,
    scenario: 'MULTIPLE_ACTIVE_ORDERS',
    count: activeOrders.length,
    message: `You currently have ${activeOrders.length} active orders. Which one would you like to track?`,
    orders: activeOrders.map((o, idx) => {
      const token = o.tokenNumber || (o.orderId ? o.orderId.slice(-3) : '---');
      const cName = o.pickupCanteenName || canteenNameMap.get(o.canteenId) || o.canteenId;
      const oDate = o.orderPlacedAtLocal || [o.orderDate, o.orderTime].filter(Boolean).join(', ') || (o.createdAt ? new Date(o.createdAt).toLocaleString('en-IN') : 'Today');
      const itemsList = (o.items || []).map(it => `${it.name} x${it.quantity || 1}`);
      return {
        orderIndex: idx + 1,
        orderId: o.orderId,
        tokenNumber: token,
        canteenName: cName,
        canteenId: o.canteenId,
        status: o.status,
        statusExplanation: getStatusExplanation(o.status, o.orderId, token),
        paymentStatus: o.paymentStatus || 'PENDING',
        totalAmount: o.totalAmount,
        totalFormatted: `₹${o.totalAmount}`,
        orderDate: oDate,
        itemsSummary: itemsList.join(', '),
        items: (o.items || []).map(it => ({
          itemId: it.itemId || '',
          name: it.name,
          quantity: it.quantity || 1,
          price: it.price || 0,
        })),
        customerPickupTime: o.customerPickupTime || 'ASAP',
        estimatedReadyTime: o.estimatedReadyTime || (o.estimatedPrepMinutes ? `${o.estimatedPrepMinutes} mins` : 'In preparation'),
        estimatedPrepMinutes: o.estimatedPrepMinutes || null,
        pickupLocation: o.pickupLocation || o.pickupCounter || 'Counter 1',
      };
    }),
  };
}

/**
 * Tool: get_my_orders
 */
async function executeGetMyOrders(args = {}, authenticatedStudent = {}) {
  if (!authenticatedStudent || !authenticatedStudent.isAuthenticated || !authenticatedStudent.studentId || authenticatedStudent.studentId === 'guest_student') {
    return {
      success: false,
      authenticated: false,
      error: 'You need to be logged in to view your orders. Please log in to your QuickBite student account.',
    };
  }

  const identities = await resolveStudentIdentities(authenticatedStudent);
  if (identities.length === 0) {
    return { success: true, count: 0, orders: [], message: 'No orders found.' };
  }

  const query = { ...buildOrderOwnershipFilter(identities) };

  if (args.activeOnly === true) {
    query.status = { $nin: TERMINAL_STATUSES };
  }

  const limit = Math.min(Math.max(parseInt(args.limit, 10) || 5, 1), 10);

  let orders = [];
  try {
    orders = await Order.find(query)
      .sort({ createdAt: -1, orderPlacedAt: -1 })
      .limit(limit)
      .lean();
  } catch (err) {
    console.error(`[AiToolsService] get_my_orders DB error for student=${authenticatedStudent.studentId}: ${err.message}`);
    return {
      success: false,
      dbError: true,
      serviceUnavailable: true,
      error: 'Unable to retrieve your orders right now due to a service error. Please try again shortly.',
    };
  }
  console.info(`[AiToolsService] get_my_orders: student=${authenticatedStudent.studentId}, activeOnly=${Boolean(args.activeOnly)}, count=${orders.length}`);

  return {
    success: true,
    authenticated: true,
    studentName: authenticatedStudent.studentName || 'Student',
    count: orders.length,
    activeOnly: Boolean(args.activeOnly),
    orders: orders.map(order => ({
      orderId: order.orderId,
      tokenNumber: order.tokenNumber || (order.orderId ? order.orderId.slice(-3) : ''),
      canteenId: order.canteenId,
      canteenName: order.pickupCanteenName || order.canteenId,
      status: order.status,
      statusExplanation: getStatusExplanation(order.status, order.orderId, order.tokenNumber),
      totalAmount: order.totalAmount,
      totalFormatted: `₹${order.totalAmount}`,
      paymentStatus: order.paymentStatus || 'PAID',
      itemCount: (order.items || []).reduce((acc, it) => acc + (it.quantity || 1), 0),
      items: (order.items || []).map(it => ({
        name: it.name,
        quantity: it.quantity || 1,
        price: it.price,
        subtotal: it.subtotal || (it.price * (it.quantity || 1)),
      })),
      placedAt: order.orderPlacedAtLocal || order.orderTime || (order.createdAt ? new Date(order.createdAt).toLocaleTimeString('en-IN') : ''),
      pickupTime: order.customerPickupTime || 'ASAP',
      estimatedReadyTime: order.estimatedReadyTime || '',
      timeline: buildOrderTimeline(order),
    })),
  };
}

/**
 * Tool: get_order_tracking
 */
async function executeGetOrderTracking(args = {}, authenticatedStudent = {}) {
  const orderId = String(args.orderId || '').trim();
  if (!orderId) {
    return {
      success: false,
      error: 'orderId is required to track an order (e.g. "ORD-123456").',
    };
  }

  if (!authenticatedStudent || !authenticatedStudent.isAuthenticated || !authenticatedStudent.studentId || authenticatedStudent.studentId === 'guest_student') {
    return {
      success: false,
      authenticated: false,
      error: 'You need to be logged in to track orders.',
    };
  }

  let order = null;
  try {
    order = await Order.findOne({
      $or: [
        { orderId: orderId },
        { orderId: orderId.toUpperCase() },
        { orderId: new RegExp('^' + escapeRegex(orderId) + '$', 'i') },
        { tokenNumber: orderId },
      ],
    }).lean();
  } catch (err) {
    console.error(`[AiToolsService] get_order_tracking DB error for orderId=${orderId}: ${err.message}`);
    return {
      success: false,
      dbError: true,
      serviceUnavailable: true,
      error: 'Order tracking service is temporarily unavailable. Please try again shortly.',
    };
  }
  console.info(`[AiToolsService] get_order_tracking: student=${authenticatedStudent.studentId}, orderId=${orderId}, found=${Boolean(order)}`);

  if (!order) {
    return {
      success: false,
      found: false,
      error: `Order #${orderId} was not found. Please double-check your order ID.`,
    };
  }

  const identities = await resolveStudentIdentities(authenticatedStudent);
  const isOwner = identities.some(id =>
    String(id).toLowerCase() === String(order.studentId || '').toLowerCase() ||
    (order.studentRollNumber && String(id).toLowerCase() === String(order.studentRollNumber).toLowerCase())
  );

  if (!isOwner) {
    return {
      success: false,
      found: true,
      forbidden: true,
      error: 'For privacy and security, I can only provide details and tracking for your own orders.',
    };
  }

  const tokenNumber = order.tokenNumber || (order.orderId ? order.orderId.slice(-3) : '');
  const itemsSummary = (order.items || []).map(i => `${i.name} x${i.quantity || 1}`).join(', ');
  const timeline = buildOrderTimeline(order);

  return {
    success: true,
    found: true,
    orderId: order.orderId,
    tokenNumber,
    canteenId: order.canteenId,
    canteenName: order.pickupCanteenName || order.canteenId,
    status: order.status,
    statusExplanation: getStatusExplanation(order.status, order.orderId, tokenNumber),
    paymentStatus: order.paymentStatus || 'PAID',
    totalAmount: order.totalAmount,
    totalFormatted: `₹${order.totalAmount}`,
    itemsSummary,
    items: (order.items || []).map(i => ({
      name: i.name,
      quantity: i.quantity || 1,
      price: i.price,
      subtotal: i.subtotal || (i.price * (i.quantity || 1)),
    })),
    customerPickupTime: order.customerPickupTime || 'ASAP',
    estimatedReadyTime: order.estimatedReadyTime || 'In preparation',
    pickupLocation: order.pickupLocation || order.pickupCounter || 'Counter 1',
    prepMinutes: order.estimatedPrepMinutes || 7,
    timeline,
    statusHistory: (order.statusHistory || []).map(sh => ({
      status: sh.status,
      timestamp: sh.timestampLocal || (sh.timestamp ? sh.timestamp.toISOString() : ''),
    })),
  };
}

/**
 * Tool: get_menu_items
 */
async function executeGetMenuItems(args = {}, requestContext = {}) {
  const canteenId = (args.canteenId || requestContext.selectedCanteenId || '').trim();
  if (!canteenId) {
    return {
      success: false,
      error: 'canteenId is required. Please specify a canteen (e.g. canteen_33, canteen_34, canteen_38).',
    };
  }

  const canteen = await Canteen.findOne({ id: canteenId }).lean();
  const canteenName = canteen ? canteen.name : canteenId;

  const queryFilter = { canteenId };

  if (args.availableOnly !== false) {
    queryFilter.available = true;
  }

  if (args.category && typeof args.category === 'string' && args.category.trim()) {
    queryFilter.category = new RegExp('^' + escapeRegex(args.category.trim()), 'i');
  }

  if (args.query && typeof args.query === 'string' && args.query.trim()) {
    const escaped = escapeRegex(args.query.trim());
    queryFilter.$or = [
      { name: new RegExp(escaped, 'i') },
      { description: new RegExp(escaped, 'i') },
      { ingredients: new RegExp(escaped, 'i') },
    ];
  }

  const items = await Item.find(queryFilter)
    .select('id name description price category available stock preparationTime prepMinutes rating reviewCount ingredients isCustom imageUrl isVeg')
    .sort({ rating: -1, orderCount: -1 })
    .limit(25)
    .lean();

  return {
    success: true,
    canteenId,
    canteenName,
    isCanteenOpen: canteen ? canteen.isOpen : true,
    totalFound: items.length,
    items: items.map(item => ({
      itemId: item.id,
      id: item.id,
      canteenId,
      canteenName,
      name: item.name,
      description: item.description || '',
      price: item.price,
      priceFormatted: `₹${item.price}`,
      category: item.category,
      imageUrl: item.imageUrl || '',
      available: item.available !== false,
      stock: item.stock,
      prepTime: item.preparationTime || `${item.prepMinutes || 7} min`,
      rating: item.rating || 4.5,
      reviewCount: item.reviewCount || 0,
      ingredients: item.ingredients || [],
      isVeg: item.isVeg !== false,
    })),
  };
}

/**
 * Tool: get_canteen_details
 */
async function executeGetCanteenDetails(args = {}, requestContext = {}) {
  const canteenId = (args.canteenId || requestContext.selectedCanteenId || '').trim();
  if (!canteenId) {
    return {
      success: false,
      error: 'canteenId is required (e.g. canteen_33, canteen_34, canteen_38).',
    };
  }

  const canteen = await Canteen.findOne({
    $or: [{ id: canteenId }, { block: canteenId }, { name: new RegExp(escapeRegex(canteenId), 'i') }],
  }).lean();

  if (!canteen) {
    return {
      success: false,
      error: `Canteen "${canteenId}" was not found in QuickBite records. Available canteens are Block 33 (Govinda's Kitchen), Block 34 (Talk of the Town), and Block 38 (Cafe).`,
    };
  }

  return {
    success: true,
    canteenId: canteen.id,
    name: canteen.name,
    block: canteen.block,
    location: canteen.location || `Block ${canteen.block}`,
    floor: canteen.floorInfo || 'Ground Floor',
    isOpen: Boolean(canteen.isOpen),
    closeReason: canteen.closeReason || '',
    operatingHours: canteen.timings || '7:00 AM – 10:00 PM',
    specialty: canteen.specialty || '',
    avgWaitMinutes: canteen.avgWaitMinutes || 5,
  };
}

async function computeCartBreakdown(rawItems = [], canteenId = '', fulfillmentType = 'TAKEAWAY') {
  if (!rawItems || rawItems.length === 0) {
    return {
      isEmpty: true,
      canteenId: '',
      canteenName: '',
      isCanteenOpen: true,
      itemCount: 0,
      items: [],
      itemsSubtotal: 0,
      packagingCharge: 0,
      taxAmount: 0,
      totalAmount: 0,
      fulfillmentType: String(fulfillmentType || 'TAKEAWAY').toUpperCase() === 'DINE_IN' ? 'DINE_IN' : 'TAKEAWAY',
      unavailableItems: [],
    };
  }

  const itemIds = rawItems.map(it => it.itemId || it.id).filter(Boolean);
  const dbItems = await Item.find({ id: { $in: itemIds } }).lean();
  const dbItemMap = new Map(dbItems.map(d => [d.id, d]));

  let resolvedCanteenId = canteenId || '';
  let verifiedSubtotal = 0;
  const verifiedItems = [];
  const unavailableItems = [];

  for (const item of rawItems) {
    const itemId = item.itemId || item.id;
    const dbItem = dbItemMap.get(itemId);
    if (!dbItem) continue;

    if (!resolvedCanteenId && dbItem.canteenId) {
      resolvedCanteenId = dbItem.canteenId;
    }

    const quantity = Math.max(parseInt(item.quantity, 10) || 1, 1);
    const isAvail = dbItem.available !== false && (typeof dbItem.stock !== 'number' || dbItem.stock === 0 || dbItem.stock >= quantity);
    if (!isAvail) {
      unavailableItems.push(dbItem.name);
    }

    const verifiedPrice = dbItem.price;
    const subtotal = verifiedPrice * quantity;
    verifiedSubtotal += subtotal;

    verifiedItems.push({
      itemId: dbItem.id,
      id: dbItem.id,
      name: dbItem.name,
      price: verifiedPrice,
      priceFormatted: `₹${verifiedPrice}`,
      quantity,
      subtotal,
      subtotalFormatted: `₹${subtotal}`,
      imageUrl: dbItem.imageUrl || '',
      available: dbItem.available !== false,
      prepTime: dbItem.preparationTime || `${dbItem.prepMinutes || 7} min`,
      canteenId: dbItem.canteenId,
    });
  }

  let canteenName = resolvedCanteenId;
  let isCanteenOpen = true;
  let canteen = null;
  if (resolvedCanteenId) {
    canteen = await Canteen.findOne({ id: resolvedCanteenId }).lean();
    if (canteen) {
      canteenName = canteen.name;
      isCanteenOpen = canteen.isOpen !== false;
    }
  }

  const normalizedFulfillment = String(fulfillmentType || 'TAKEAWAY').toUpperCase() === 'DINE_IN' ? 'DINE_IN' : 'TAKEAWAY';
  const packagingCharge = (verifiedItems.length > 0 && normalizedFulfillment === 'TAKEAWAY')
    ? (canteen && typeof canteen.packagingCharge === 'number' ? canteen.packagingCharge : 10)
    : 0;
  const taxRate = canteen && typeof canteen.taxRate === 'number' ? canteen.taxRate : 0.05;
  const taxAmount = verifiedItems.length > 0 ? Math.round(verifiedSubtotal * taxRate) : 0;
  const totalAmount = verifiedSubtotal + packagingCharge + taxAmount;

  return {
    isEmpty: verifiedItems.length === 0,
    canteenId: resolvedCanteenId,
    canteenName,
    isCanteenOpen,
    fulfillmentType: normalizedFulfillment,
    itemCount: verifiedItems.reduce((acc, it) => acc + it.quantity, 0),
    items: verifiedItems,
    itemsSubtotal: verifiedSubtotal,
    subtotal: verifiedSubtotal,
    packagingCharge,
    taxAmount,
    totalAmount,
    totalFormatted: `₹${totalAmount}`,
    unavailableItems,
  };
}

/**
 * Tool: get_cart_details
 */
async function executeGetCartDetails(args = {}, authenticatedStudent = {}, requestContext = {}) {
  if (!authenticatedStudent || !authenticatedStudent.isAuthenticated || !authenticatedStudent.studentId || authenticatedStudent.studentId === 'guest_student') {
    return {
      success: false,
      authenticated: false,
      error: 'Please log in to view your cart details.',
    };
  }

  const identities = await resolveStudentIdentities(authenticatedStudent);
  const cartDoc = await Cart.findOne({ studentId: { $in: identities } }).lean();

  let rawItems = cartDoc?.items;
  let canteenId = cartDoc?.canteenId || requestContext.selectedCanteenId || '';

  if ((!rawItems || rawItems.length === 0) && requestContext.cartItems && Array.isArray(requestContext.cartItems) && requestContext.cartItems.length > 0) {
    rawItems = requestContext.cartItems;
    if (!canteenId && requestContext.cartCanteenId) {
      canteenId = requestContext.cartCanteenId;
    }
  }

  if (!rawItems || rawItems.length === 0) {
    return {
      success: true,
      isEmpty: true,
      itemCount: 0,
      itemsSubtotal: 0,
      packagingCharge: 0,
      taxAmount: 0,
      totalAmount: 0,
      totalFormatted: '₹0',
      items: [],
      message: 'Your cart is currently empty. Explore the canteen menu to add delicious items!',
    };
  }

  const breakdown = await computeCartBreakdown(rawItems, canteenId, args.fulfillmentType || 'TAKEAWAY');
  return {
    success: true,
    ...breakdown,
  };
}

/**
 * Tool: get_food_reviews
 */
async function executeGetFoodReviews(args = {}) {
  const itemId = String(args.itemId || '').trim();
  const canteenId = String(args.canteenId || '').trim();

  if (!itemId && !canteenId) {
    return {
      success: false,
      error: 'Either itemId or canteenId is required to retrieve reviews.',
    };
  }

  const query = {};
  let itemName = '';
  let itemRating = null;

  if (itemId) {
    query.itemId = itemId;
    const item = await Item.findOne({ id: itemId }).select('name rating reviewCount').lean();
    if (item) {
      itemName = item.name;
      itemRating = item.rating;
    }
  } else if (canteenId) {
    query.canteenId = canteenId;
  }

  const limit = Math.min(Math.max(parseInt(args.limit, 10) || 5, 1), 10);
  const reviews = await Review.find(query)
    .sort({ createdAt: -1 })
    .limit(limit)
    .lean();

  if (reviews.length === 0) {
    return {
      success: true,
      count: 0,
      itemName: itemName || undefined,
      averageRating: itemRating || undefined,
      reviews: [],
      message: itemId ? `No reviews have been written for ${itemName || 'this dish'} yet.` : 'No reviews found for this canteen yet.',
    };
  }

  const avgRating = reviews.reduce((acc, r) => acc + (r.rating || 5), 0) / reviews.length;

  return {
    success: true,
    count: reviews.length,
    itemId: itemId || undefined,
    itemName: itemName || undefined,
    averageRating: itemRating || parseFloat(avgRating.toFixed(1)),
    reviews: reviews.map(r => ({
      rating: r.rating,
      comment: r.comment || '',
      userName: r.userName || 'Campus Foodie',
      date: r.createdAt ? new Date(r.createdAt).toLocaleDateString('en-IN') : '',
    })),
  };
}

/**
 * Tool: search_food_item
 * Searches for a specific dish by name across campus canteens.
 * First checks target canteen (or selected canteen); if not found, checks all canteens.
 * Returns availability, price, canteen name, prep time, or realistic alternatives if not found anywhere.
 */
async function executeSearchFoodItem(args = {}, requestContext = {}) {
  const rawQuery = String(args.dishName || '').trim();
  if (!rawQuery) {
    return {
      success: false,
      error: 'dishName is required to search for a food item.',
    };
  }

  const sanitizedQuery = rawQuery
    .replace(/^(are\s+there\s+any|are\s+there|is\s+there|do\s+you\s+have|can\s+i\s+get|what\s+is\s+the\s+price\s+of|what\s+is\s+the\s+price|how\s+much\s+is|show\s+me|find)\s+/i, '')
    .replace(/\s+(available|available\s+today|on\s+the\s+menu|in\s+canteen|here|please)\??$/i, '')
    .trim();

  const searchKeyword = sanitizedQuery || rawQuery;
  const escaped = escapeRegex(searchKeyword);
  const targetCanteenId = (args.canteenId || requestContext.selectedCanteenId || '').trim();

  let allCanteens = [];
  let allMatchingItems = [];
  try {
    [allCanteens, allMatchingItems] = await Promise.all([
      Canteen.find({}).lean(),
      Item.find({ name: new RegExp(escaped, 'i') }).lean(),
    ]);
  } catch (err) {
    console.error(`[AiToolsService] search_food_item DB error for query="${searchKeyword}": ${err.message}`);
    return {
      success: false,
      dbError: true,
      serviceUnavailable: true,
      error: 'Menu search is temporarily unavailable right now. Please try again shortly.',
    };
  }
  const canteenMap = new Map((allCanteens || []).map(c => [c.id, c]));

  // Prioritize items in the student's selected canteen first
  if (targetCanteenId && allMatchingItems.length > 1) {
    allMatchingItems.sort((a, b) => {
      const aMatch = a.canteenId === targetCanteenId ? 0 : 1;
      const bMatch = b.canteenId === targetCanteenId ? 0 : 1;
      return aMatch - bMatch;
    });
  }

  const foundInSelectedCanteen = targetCanteenId
    ? allMatchingItems.some(item => item.canteenId === targetCanteenId)
    : allMatchingItems.length > 0;

  if (allMatchingItems.length > 0) {
    const formatted = allMatchingItems.map(item => {
      const c = canteenMap.get(item.canteenId);
      const isAvailable = item.available !== false;
      return {
        id: item.id,
        itemId: item.id,
        name: item.name,
        price: item.price,
        priceFormatted: `₹${item.price}`,
        canteenId: item.canteenId,
        canteenName: c ? c.name : item.canteenId,
        canteenIsOpen: c ? c.isOpen !== false : true,
        imageUrl: item.imageUrl || '',
        available: isAvailable,
        isAvailable,
        rating: item.rating || 4.5,
        prepTime: item.preparationTime || `${item.prepMinutes || 7} min`,
        category: item.category,
      };
    });

    const availableItems = formatted.filter(i => i.isAvailable);
    const hasAvailable = availableItems.length > 0;

    let responseMessage = '';
    if (hasAvailable) {
      const top = availableItems[0];
      responseMessage = `Yes! ${top.name} is available at ${top.canteenName} for ${top.priceFormatted} (Rating: ${top.rating}⭐, Prep time: ${top.prepTime}).`;
      if (availableItems.length > 1) {
        responseMessage += ` It is also available at ${availableItems.slice(1).map(i => `${i.canteenName} (${i.priceFormatted})`).join(', ')}.`;
      }
    } else {
      const top = formatted[0];
      responseMessage = `${top.name} is on the menu at ${top.canteenName} (${top.priceFormatted}), but it is currently SOLD OUT / unavailable.`;
    }

    return {
      success: true,
      found: true,
      foundInSelectedCanteen,
      selectedCanteenId: targetCanteenId || null,
      dishSearched: searchKeyword,
      count: formatted.length,
      isAvailable: hasAvailable,
      items: formatted,
      message: responseMessage,
    };
  }

  let alternativeItems = [];
  if (targetCanteenId) {
    alternativeItems = await Item.find({
      canteenId: targetCanteenId,
      available: { $ne: false },
    }).sort({ rating: -1, orderCount: -1 }).limit(3).lean();
  }
  if (alternativeItems.length === 0) {
    alternativeItems = await Item.find({
      available: { $ne: false },
    }).sort({ rating: -1, orderCount: -1 }).limit(3).lean();
  }

  const alternatives = alternativeItems.map(item => ({
    id: item.id,
    itemId: item.id,
    name: item.name,
    price: item.price,
    priceFormatted: `₹${item.price}`,
    canteenId: item.canteenId,
    canteenName: canteenMap.get(item.canteenId)?.name || item.canteenId,
    imageUrl: item.imageUrl || '',
    rating: item.rating || 4.5,
    available: item.available !== false,
    prepTime: item.preparationTime || `${item.prepMinutes || 7} min`,
    category: item.category || 'QUICK_ORDER',
  }));

  const altList = alternatives.map(a => `${a.name} (${a.priceFormatted} at ${a.canteenName})`).join(', ');

  return {
    success: true,
    found: false,
    isAvailable: false,
    dishSearched: searchKeyword,
    items: [],
    alternatives,
    message: `"${searchKeyword}" is not currently offered on any campus canteen menu. However, you might enjoy these available options: ${altList}.`,
  };
}

/**
 * Tool: get_favourite_items
 * Retrieves student's saved favourite food items with live pricing and availability.
 */
async function executeGetFavouriteItems(args = {}, authenticatedStudent = {}) {
  const identities = await resolveStudentIdentities(authenticatedStudent);
  if (!identities || identities.length === 0) {
    return {
      success: false,
      authenticated: false,
      error: 'You need to be logged in to view your favourite items.',
    };
  }

  const student = await User.findOne({
    $or: identities.map(id => ({ uid: id }))
      .concat(identities.map(id => ({ registrationNumber: id })))
      .concat(identities.map(id => ({ email: id.toLowerCase() }))),
  }).lean();

  const favoriteIds = student?.favorites || [];
  if (favoriteIds.length === 0) {
    return {
      success: true,
      count: 0,
      items: [],
      message: "You haven't added any items to your favourites yet. Tap the heart icon on any dish to save your favourites!",
    };
  }

  const allCanteens = await Canteen.find({}).lean();
  const canteenMap = new Map((allCanteens || []).map(c => [c.id, c]));

  const limit = Math.min(Math.max(parseInt(args.limit, 10) || 10, 1), 20);
  const items = await Item.find({
    id: { $in: favoriteIds },
  }).limit(limit).lean();

  const mapped = items.map(item => ({
    id: item.id,
    name: item.name,
    price: item.price,
    priceFormatted: `₹${item.price}`,
    canteenId: item.canteenId,
    canteenName: canteenMap.get(item.canteenId)?.name || item.canteenId,
    available: item.available !== false,
    rating: item.rating || 4.5,
    category: item.category,
    prepTime: item.preparationTime || `${item.prepMinutes || 7} min`,
  }));

  const listText = mapped.map(i => `• ${i.name} - ${i.priceFormatted} (${i.canteenName}) [${i.available ? 'Available' : 'Sold Out'}]`).join('\n');

  return {
    success: true,
    count: mapped.length,
    items: mapped,
    message: `Here are your saved favourite dishes:\n\n${listText}`,
  };
}

/**
 * Tool: get_recent_orders
 * Retrieves student's past order history from MongoDB.
 */
async function executeGetRecentOrders(args = {}, authenticatedStudent = {}) {
  const identities = await resolveStudentIdentities(authenticatedStudent);
  if (!identities || identities.length === 0) {
    return {
      success: false,
      authenticated: false,
      error: 'You need to be logged in to view your recent orders.',
    };
  }

  const limit = Math.min(Math.max(parseInt(args.limit, 10) || 5, 1), 10);
  const dateFilter = String(args.dateFilter || 'all').toLowerCase().trim();
  const query = { ...buildOrderOwnershipFilter(identities) };

  if (dateFilter === 'today' || dateFilter === 'yesterday') {
    const now = new Date();
    const IST_OFFSET_MS = 5.5 * 60 * 60 * 1000;
    const istNow = new Date(now.getTime() + IST_OFFSET_MS);
    const istTodayStart = new Date(Date.UTC(istNow.getUTCFullYear(), istNow.getUTCMonth(), istNow.getUTCDate()));
    const todayStartUtc = new Date(istTodayStart.getTime() - IST_OFFSET_MS);
    const todayEndUtc = new Date(todayStartUtc.getTime() + 24 * 60 * 60 * 1000 - 1);

    if (dateFilter === 'today') {
      query.$or = [
        { orderPlacedAt: { $gte: todayStartUtc, $lte: todayEndUtc } },
        { orderPlacedAt: null, createdAt: { $gte: todayStartUtc, $lte: todayEndUtc } },
      ];
    } else {
      const yesterdayStartUtc = new Date(todayStartUtc.getTime() - 24 * 60 * 60 * 1000);
      const yesterdayEndUtc = new Date(todayStartUtc.getTime() - 1);
      query.$or = [
        { orderPlacedAt: { $gte: yesterdayStartUtc, $lte: yesterdayEndUtc } },
        { orderPlacedAt: null, createdAt: { $gte: yesterdayStartUtc, $lte: yesterdayEndUtc } },
      ];
    }
  }

  const mongoose = require('mongoose');
  const shouldCount = mongoose.connection.readyState === 1 || !Order.countDocuments.toString().includes('model.countDocuments');
  const [countedOrders, orders, allCanteens] = await Promise.all([
    shouldCount ? Order.countDocuments({ studentId: { $in: identities } }).catch(() => null) : Promise.resolve(null),
    Order.find(query).sort({ createdAt: -1, orderPlacedAt: -1 }).limit(limit).lean(),
    Canteen.find({}).lean().catch(() => []),
  ]);
  const totalOrdersCount = typeof countedOrders === 'number' ? countedOrders : (orders ? orders.length : 0);

  const canteenMap = new Map((allCanteens || []).map(c => [c.id, c.name]));

  if (!orders || orders.length === 0) {
    const msg = dateFilter === 'yesterday'
      ? "You didn't place any orders yesterday."
      : dateFilter === 'today'
        ? "You haven't placed any orders today yet."
        : "You haven't placed any orders yet. Explore the menu to place your first order!";
    return {
      success: true,
      count: 0,
      totalOrdersCount,
      orders: [],
      message: msg,
    };
  }

  const mapped = orders.map(o => {
    const itemsSummary = (o.items || []).map(i => `${i.name} x${i.quantity}`).join(', ');
    const dateFormatted = o.orderPlacedAtLocal || o.orderTime || (o.createdAt ? new Date(o.createdAt).toLocaleDateString('en-IN') : 'Recent');
    return {
      orderId: o.orderId,
      canteenName: o.pickupCanteenName || o.canteenName || canteenMap.get(o.canteenId) || o.canteenId,
      status: o.status,
      paymentStatus: o.paymentStatus || 'PAID',
      items: itemsSummary,
      totalAmount: o.totalAmount,
      totalFormatted: `₹${o.totalAmount}`,
      estimatedReadyTime: o.estimatedReadyTime || (o.estimatedPrepMinutes ? `${o.estimatedPrepMinutes} mins` : ''),
      orderDate: dateFormatted,
    };
  });

  const listText = mapped.map((o, idx) =>
    `${idx + 1}. Order #${o.orderId} at ${o.canteenName}: ${o.items} — ${o.totalFormatted} (${o.status}, ${o.paymentStatus})`
  ).join('\n');

  return {
    success: true,
    count: mapped.length,
    totalOrdersCount,
    orders: mapped,
    message: `Here are your ${dateFilter !== 'all' ? `${dateFilter}'s ` : 'recent '}orders (Total placed: ${totalOrdersCount}):\n\n${listText}`,
  };
}

/**
 * Tool: get_food_item_details
 */
async function executeGetFoodItemDetails(args = {}) {
  const query = String(args.itemId || '').trim();
  if (!query) {
    return { success: false, error: 'itemId or dish name is required.' };
  }
  const escaped = escapeRegex(query);
  const item = await Item.findOne({
    $or: [
      { id: query },
      { name: new RegExp('^' + escaped + '$', 'i') },
      { name: new RegExp(escaped, 'i') },
    ],
  }).lean();

  if (!item) {
    return {
      success: false,
      found: false,
      error: `"${query}" was not found on any campus canteen menu.`,
    };
  }

  const canteen = await Canteen.findOne({ id: item.canteenId }).lean().catch(() => null);
  return {
    success: true,
    found: true,
    id: item.id,
    name: item.name,
    description: item.description || '',
    ingredients: item.ingredients || [],
    price: item.price,
    priceFormatted: `₹${item.price}`,
    category: item.category,
    canteenId: item.canteenId,
    canteenName: canteen ? canteen.name : item.canteenId,
    available: item.available !== false,
    prepTime: item.preparationTime || `${item.prepMinutes || 7} mins`,
    rating: item.rating || 4.5,
    isVeg: item.isVeg !== false,
    customizationOptions: item.customizationOptions || [],
    addons: item.addons || [],
  };
}

/**
 * Tool: get_user_preferences
 */
async function executeGetUserPreferences(authenticatedStudent = {}) {
  const mem = await aiMemoryService.getStudentMemory(authenticatedStudent);
  if (!mem) {
    return {
      success: false,
      authenticated: false,
      error: 'Please log in to view your saved preferences.',
    };
  }
  const identities = await resolveStudentIdentities(authenticatedStudent);
  const allCanteens = await Canteen.find({}).lean().catch(() => []);
  const orderingContext = await aiMemoryService.computeOrderingContext(identities, allCanteens);

  return {
    success: true,
    authenticated: true,
    preferences: mem.preferences,
    orderingContext,
    discussedItems: mem.interactionHistory?.discussedItems || [],
  };
}

/**
 * Tool: save_user_preference
 */
async function executeSaveUserPreference(args = {}, authenticatedStudent = {}) {
  if (!authenticatedStudent?.isAuthenticated) {
    return {
      success: false,
      authenticated: false,
      error: 'Please log in so I can save your food preferences.',
    };
  }
  const updates = {};
  if (args.dietary) updates.dietary = args.dietary;
  if (args.spiceLevel) updates.spiceLevel = args.spiceLevel;
  if (args.note) updates.addNote = args.note;
  if (args.dislikedItem) {
    const existing = await aiMemoryService.getStudentMemory(authenticatedStudent);
    const currentDislikes = existing?.preferences?.dislikedItems || [];
    updates.dislikedItems = [...new Set([...currentDislikes, String(args.dislikedItem).trim()])];
    if (!updates.addNote) updates.addNote = `Avoids ${String(args.dislikedItem).trim()}`;
  }

  const updated = await aiMemoryService.updateUserPreferences(authenticatedStudent, updates);
  if (!updated) {
    return { success: false, error: 'Could not save preference right now.' };
  }
  return {
    success: true,
    preferences: updated.preferences,
    message: 'Preference saved for your future recommendations.',
  };
}

async function findOrSeedStudentCart(authenticatedStudent, requestContext = {}) {
  const identities = await resolveStudentIdentities(authenticatedStudent);
  const canonicalId = authenticatedStudent.studentId;
  let cart = await Cart.findOne({ studentId: { $in: identities.length > 0 ? identities : [canonicalId] } });
  if (!cart) {
    cart = new Cart({
      studentId: canonicalId,
      canteenId: requestContext.cartCanteenId || requestContext.selectedCanteenId || '',
      items: [],
      subtotal: 0,
      totalAmount: 0,
    });
  }
  if (cart.items.length === 0 && Array.isArray(requestContext.cartItems) && requestContext.cartItems.length > 0) {
    for (const ci of requestContext.cartItems) {
      const id = ci.itemId || ci.id;
      if (!id) continue;
      cart.items.push({
        itemId: id,
        name: ci.name || 'Item',
        price: Number(ci.price) || 0,
        quantity: Math.max(1, parseInt(ci.quantity, 10) || 1),
      });
    }
    if (requestContext.cartCanteenId) cart.canteenId = requestContext.cartCanteenId;
  }
  return cart;
}

/**
 * Tool: manage_cart
 * Adds, updates, removes, or clears items in the student's cart with authoritative DB pricing.
 */
async function executeManageCart(args = {}, authenticatedStudent = {}, requestContext = {}) {
  const studentId = authenticatedStudent?.studentId;
  if (!authenticatedStudent?.isAuthenticated || !studentId || studentId === 'guest_student') {
    return {
      success: false,
      authenticated: false,
      error: 'Please log in to update your cart.',
    };
  }

  const action = String(args.action || '').toLowerCase().trim();

  if (action === 'clear') {
    const identities = await resolveStudentIdentities(authenticatedStudent);
    const cart = await Cart.findOne({ studentId: { $in: identities.length > 0 ? identities : [studentId] } });
    if (cart) {
      cart.items = [];
      cart.canteenId = '';
      cart.subtotal = 0;
      cart.totalAmount = 0;
      cart.updatedAt = new Date();
      await cart.save();
    }
    return {
      success: true,
      action: 'clear',
      isEmpty: true,
      itemCount: 0,
      items: [],
      subtotal: 0,
      totalAmount: 0,
      totalFormatted: '₹0',
      message: 'Your cart has been cleared.',
    };
  }

  const dishQuery = String(args.dishNameOrId || '').trim();
  if (!dishQuery) {
    return {
      success: false,
      error: 'dishNameOrId is required to add, update, or remove items.',
    };
  }

  const rawQty = parseInt(args.quantity, 10);
  const quantity = Number.isNaN(rawQty) ? 1 : Math.max(rawQty, 0);

  if (action === 'add' || action === 'update') {
    const qtyToUse = action === 'add' ? Math.max(quantity, 1) : quantity;
    if (action === 'update' && qtyToUse === 0) {
      return await executeManageCart({ action: 'remove', dishNameOrId: dishQuery, quantity: 9999 }, authenticatedStudent, requestContext);
    }

    const escaped = escapeRegex(dishQuery);
    const targetCanteenId = (args.canteenId || requestContext.selectedCanteenId || '').trim();

    let item = null;
    if (targetCanteenId) {
      item = await Item.findOne({
        canteenId: targetCanteenId,
        $or: [{ id: dishQuery }, { name: new RegExp('^' + escaped + '$', 'i') }, { name: new RegExp(escaped, 'i') }],
      }).lean();
    }
    if (!item) {
      item = await Item.findOne({
        $or: [{ id: dishQuery }, { name: new RegExp('^' + escaped + '$', 'i') }, { name: new RegExp(escaped, 'i') }],
      }).lean();
    }

    if (!item) {
      return {
        success: false,
        error: `Could not find "${dishQuery}" on any canteen menu.`,
      };
    }

    if (item.available === false) {
      return {
        success: false,
        error: `Sorry, "${item.name}" is currently sold out and cannot be added to your cart.`,
      };
    }

    if (typeof item.stock === 'number' && item.stock > 0 && item.stock < qtyToUse) {
      return {
        success: false,
        error: `Only ${item.stock} portion(s) of "${item.name}" are currently in stock.`,
      };
    }

    const canteen = await Canteen.findOne({ id: item.canteenId }).lean();
    if (canteen && canteen.isOpen === false) {
      return {
        success: false,
        error: `${canteen.name} is currently closed (${canteen.closeReason || 'not accepting orders right now'}).`,
      };
    }

    const verifiedPrice = item.price;
    const cart = await findOrSeedStudentCart(authenticatedStudent, requestContext);

    if (cart.items.length > 0 && cart.canteenId && cart.canteenId !== item.canteenId) {
      cart.items = [];
      cart.canteenId = item.canteenId;
    } else if (cart.items.length === 0) {
      cart.canteenId = item.canteenId;
    }

    const existingIndex = cart.items.findIndex(i => i.itemId === item.id);
    if (existingIndex >= 0) {
      cart.items[existingIndex].quantity = action === 'update' ? qtyToUse : (cart.items[existingIndex].quantity + qtyToUse);
      cart.items[existingIndex].price = verifiedPrice;
    } else {
      cart.items.push({
        itemId: item.id,
        name: item.name,
        price: verifiedPrice,
        quantity: qtyToUse,
      });
    }

    cart.subtotal = cart.items.reduce((sum, it) => sum + (it.price * it.quantity), 0);
    cart.totalAmount = cart.subtotal;
    cart.updatedAt = new Date();
    await cart.save();

    const breakdown = await computeCartBreakdown(cart.items, cart.canteenId, 'TAKEAWAY');

    return {
      success: true,
      action,
      itemAdded: item.name,
      quantity: qtyToUse,
      price: verifiedPrice,
      ...breakdown,
      message: action === 'update'
        ? `Updated ${item.name} quantity to ${qtyToUse}. Items subtotal is ₹${breakdown.itemsSubtotal} (Estimated total with packaging & GST: ₹${breakdown.totalAmount}).`
        : `Added ${qtyToUse}x ${item.name} (₹${verifiedPrice} each) from ${breakdown.canteenName} to your cart. Items subtotal: ₹${breakdown.itemsSubtotal}.`,
    };
  }

  if (action === 'remove') {
    const cart = await findOrSeedStudentCart(authenticatedStudent, requestContext);
    if (!cart || cart.items.length === 0) {
      return {
        success: false,
        error: 'Your cart is already empty.',
      };
    }

    const escaped = escapeRegex(dishQuery);
    const existingIndex = cart.items.findIndex(i =>
      i.itemId === dishQuery || new RegExp(escaped, 'i').test(i.name)
    );

    if (existingIndex < 0) {
      return {
        success: false,
        error: `"${dishQuery}" is not in your cart.`,
      };
    }

    const removedItemName = cart.items[existingIndex].name;
    const removeQty = Math.max(quantity, 1);
    if (rawQty === 0 || Number.isNaN(rawQty) || cart.items[existingIndex].quantity <= removeQty) {
      cart.items.splice(existingIndex, 1);
    } else {
      cart.items[existingIndex].quantity -= removeQty;
    }

    if (cart.items.length === 0) {
      cart.canteenId = '';
    }

    cart.subtotal = cart.items.reduce((sum, it) => sum + (it.price * it.quantity), 0);
    cart.totalAmount = cart.subtotal;
    cart.updatedAt = new Date();
    await cart.save();

    const breakdown = await computeCartBreakdown(cart.items, cart.canteenId, 'TAKEAWAY');

    return {
      success: true,
      action: 'remove',
      itemRemoved: removedItemName,
      ...breakdown,
      message: breakdown.isEmpty
        ? `Removed ${removedItemName}. Your cart is now empty.`
        : `Removed ${removedItemName} from your cart. Items subtotal is now ₹${breakdown.itemsSubtotal}.`,
    };
  }

  return {
    success: false,
    error: `Unknown cart action: "${action}". Supported actions are "add", "update", "remove", and "clear".`,
  };
}

/**
 * Tool: get_user_profile
 */
async function executeGetUserProfile(authenticatedStudent = {}) {
  if (!authenticatedStudent?.isAuthenticated || !authenticatedStudent?.studentId || authenticatedStudent.studentId === 'guest_student') {
    return { success: false, authenticated: false, error: 'Please log in to view your profile.' };
  }
  const identities = await resolveStudentIdentities(authenticatedStudent);
  const user = await User.findOne({
    $or: [
      { uid: { $in: identities } },
      { registrationNumber: { $in: identities } },
      { email: { $in: identities } },
    ],
  }).select('-password').lean();

  return {
    success: true,
    authenticated: true,
    name: user?.name || authenticatedStudent.studentName || 'Student',
    email: user?.email || authenticatedStudent.studentEmail || '',
    registrationNumber: user?.registrationNumber || authenticatedStudent.registrationNumber || '',
    department: user?.department || '',
    course: user?.course || '',
    phone: user?.phone || '',
  };
}

/**
 * Tool: get_available_canteens
 */
async function executeGetAvailableCanteens() {
  const canteens = await Canteen.find({}).lean();
  return {
    success: true,
    count: canteens.length,
    canteens: canteens.map(c => ({
      canteenId: c.id,
      name: c.name,
      block: c.block || '',
      location: c.location || '',
      floorInfo: c.floorInfo || '',
      isOpen: c.isOpen !== false,
      closeReason: c.closeReason || '',
      timings: c.timings || '7:00 AM – 10:00 PM',
      specialty: c.specialty || '',
      avgWaitMinutes: c.avgWaitMinutes || 5,
      packagingCharge: typeof c.packagingCharge === 'number' ? c.packagingCharge : 10,
      taxRate: typeof c.taxRate === 'number' ? c.taxRate : 0.05,
    })),
  };
}

/**
 * Tool: get_popular_items
 * Aggregates real Order records from MongoDB for the requested period and optional canteen.
 */
async function executeGetPopularItems(args = {}, requestContext = {}) {
  const canteenId = (args.canteenId || '').trim();
  const period = String(args.period || 'today').toLowerCase().trim();
  const limit = Math.min(Math.max(parseInt(args.limit, 10) || 6, 1), 15);

  const now = new Date();
  const IST_OFFSET_MS = 5.5 * 60 * 60 * 1000;
  const istNow = new Date(now.getTime() + IST_OFFSET_MS);
  const istTodayStart = new Date(Date
    .UTC(istNow.getUTCFullYear(), istNow.getUTCMonth(), istNow.getUTCDate()));
  const todayStartUtc = new Date(istTodayStart.getTime() - IST_OFFSET_MS);

  const matchStage = {
    status: { $nin: ['CANCELLED', 'REJECTED', 'cancelled', 'rejected', 'Cancelled', 'Rejected'] },
  };
  if (canteenId) {
    matchStage.canteenId = canteenId;
  }
  if (period === 'today') {
    matchStage.createdAt = { $gte: todayStartUtc };
  } else if (period === 'week') {
    matchStage.createdAt = { $gte: new Date(todayStartUtc.getTime() - 6 * 24 * 60 * 60 * 1000) };
  }

  let aggResults = await Order.aggregate([
    { $match: matchStage },
    { $unwind: '$items' },
    {
      $group: {
        _id: { itemId: '$items.itemId', name: '$items.name', canteenId: '$canteenId' },
        totalOrderedQty: { $sum: { $ifNull: ['$items.quantity', 1] } },
        orderFrequency: { $sum: 1 },
      },
    },
    { $sort: { totalOrderedQty: -1, orderFrequency: -1 } },
    { $limit: limit * 2 },
  ]);

  let usedPeriod = period;
  let insufficientTodayData = false;

  if (aggResults.length === 0 && period === 'today') {
    insufficientTodayData = true;
    // Check overall recent orders so we can be transparent if today has no orders yet
    const fallbackMatch = {
      status: { $nin: ['CANCELLED', 'REJECTED', 'cancelled', 'rejected', 'Cancelled', 'Rejected'] },
    };
    if (canteenId) fallbackMatch.canteenId = canteenId;
    aggResults = await Order.aggregate([
      { $match: fallbackMatch },
      { $unwind: '$items' },
      {
        $group: {
          _id: { itemId: '$items.itemId', name: '$items.name', canteenId: '$canteenId' },
          totalOrderedQty: { $sum: { $ifNull: ['$items.quantity', 1] } },
          orderFrequency: { $sum: 1 },
        },
      },
      { $sort: { totalOrderedQty: -1, orderFrequency: -1 } },
      { $limit: limit * 2 },
    ]);
    if (aggResults.length > 0) {
      usedPeriod = 'all_time_fallback';
    }
  }

  if (aggResults.length === 0) {
    return {
      success: true,
      hasEnoughData: false,
      periodRequested: period,
      canteenId: canteenId || 'all',
      items: [],
      message: canteenId
        ? `There is not enough order history for ${canteenId} yet to determine popular items.`
        : 'There is not enough order history yet to determine popular items.',
    };
  }

  const [allItems, allCanteens] = await Promise.all([
    Item.find({ available: { $ne: false } }).lean(),
    Canteen.find({}).lean(),
  ]);
  const itemById = new Map(allItems.map(i => [i.id, i]));
  const itemByName = new Map(allItems.map(i => [(i.name || '').toLowerCase().trim(), i]));
  const canteenMap = new Map(allCanteens.map(c => [c.id, c]));

  const popularItems = [];
  const seenIds = new Set();
  for (const row of aggResults) {
    const liveItem = (row._id.itemId && itemById.get(row._id.itemId)) ||
                     (row._id.name && itemByName.get(String(row._id.name).toLowerCase().trim()));
    if (!liveItem || seenIds.has(liveItem.id)) continue;
    seenIds.add(liveItem.id);
    const c = canteenMap.get(liveItem.canteenId);
    popularItems.push({
      id: liveItem.id,
      itemId: liveItem.id,
      name: liveItem.name,
      price: liveItem.price,
      priceFormatted: `₹${liveItem.price}`,
      canteenId: liveItem.canteenId,
      canteenName: c ? c.name : liveItem.canteenId,
      imageUrl: liveItem.imageUrl || '',
      prepTime: liveItem.preparationTime || `${liveItem.prepMinutes || 7} min`,
      rating: liveItem.rating || 4.5,
      available: true,
      category: liveItem.category || 'QUICK_ORDER',
      totalOrderedQty: row.totalOrderedQty,
      orderFrequency: row.orderFrequency,
    });
    if (popularItems.length >= limit) break;
  }

  return {
    success: true,
    hasEnoughData: popularItems.length > 0,
    insufficientTodayData,
    periodRequested: period,
    periodUsed: usedPeriod,
    canteenId: canteenId || 'all',
    count: popularItems.length,
    items: popularItems,
    message: insufficientTodayData
      ? `Not enough orders have been placed today yet to rank today's trending items, but based on overall QuickBite order history, these available dishes are the most frequently ordered.`
      : `Found ${popularItems.length} popular available item(s) based on real QuickBite order data.`,
  };
}

/**
 * Tool: get_personalized_recommendations
 * Combines live availability, budget, dietary/spice memory, order history, and time of day.
 */
async function executeGetPersonalizedRecommendations(args = {}, authenticatedStudent = {}, requestContext = {}) {
  const canteenId = (args.canteenId || '').trim();
  const maxPrice = args.maxPrice ? Number(args.maxPrice) : null;
  const excludePrevious = Boolean(args.excludePrevious);
  const mood = String(args.mood || '').toLowerCase().trim();

  const [allCanteens, mem, identities] = await Promise.all([
    Canteen.find({}).lean(),
    authenticatedStudent?.isAuthenticated ? aiMemoryService.getStudentMemory(authenticatedStudent) : Promise.resolve(null),
    authenticatedStudent?.isAuthenticated ? resolveStudentIdentities(authenticatedStudent) : Promise.resolve([]),
  ]);
  const canteenMap = new Map(allCanteens.map(c => [c.id, c]));

  const itemFilter = { available: { $ne: false } };
  if (canteenId) itemFilter.canteenId = canteenId;
  if (maxPrice && !Number.isNaN(maxPrice) && maxPrice > 0) {
    itemFilter.price = { $lte: maxPrice };
  }

  let candidates = await Item.find(itemFilter).lean();
  if (candidates.length === 0) {
    return {
      success: true,
      count: 0,
      items: [],
      message: maxPrice
        ? `No available menu items were found under ₹${maxPrice}${canteenId ? ` at ${canteenMap.get(canteenId)?.name || canteenId}` : ''}.`
        : 'No matching available items found right now.',
    };
  }

  const prefs = mem?.preferences || {};
  const effectiveDietary = (args.dietary || prefs.dietary || 'unknown').toLowerCase();
  if (effectiveDietary === 'veg') {
    const vegOnly = candidates.filter(i => i.isVeg !== false && !/(chicken|egg|mutton|fish|prawn)/i.test(i.name));
    if (vegOnly.length > 0) candidates = vegOnly;
  }
  if (prefs.spiceLevel === 'no-spicy') {
    const nonSpicy = candidates.filter(i => !/(spicy|chilli|chili|schezwan|vindaloo)/i.test(`${i.name} ${i.description || ''}`));
    if (nonSpicy.length > 0) candidates = nonSpicy;
  }
  if (Array.isArray(prefs.dislikedItems) && prefs.dislikedItems.length > 0) {
    const dislikes = prefs.dislikedItems.map(d => d.toLowerCase());
    candidates = candidates.filter(i => !dislikes.some(d => (i.name || '').toLowerCase().includes(d)));
  }

  const pastOrders = identities.length > 0
    ? await Order.find(buildOrderOwnershipFilter(identities)).sort({ createdAt: -1 }).limit(20).lean()
    : [];
  const pastItemCounts = new Map();
  for (const ord of pastOrders) {
    for (const it of ord.items || []) {
      const key = (it.name || '').toLowerCase().trim();
      if (key) pastItemCounts.set(key, (pastItemCounts.get(key) || 0) + (it.quantity || 1));
    }
  }

  const istNow = new Date(Date.now() + 5.5 * 60 * 60 * 1000);
  const hour = istNow.getUTCHours();

  const scored = candidates.map(item => {
    let score = (item.rating || 4.0) * 2;
    const nameLower = (item.name || '').toLowerCase();
    const textLower = `${nameLower} ${item.description || ''} ${item.category || ''}`.toLowerCase();
    const pastCount = pastItemCounts.get(nameLower) || 0;

    if (excludePrevious) {
      if (pastCount > 0) score -= 10;
    } else if (pastCount > 0) {
      score += Math.min(pastCount * 1.5, 6);
    }

    if (prefs.preferredCanteenId && item.canteenId === prefs.preferredCanteenId) {
      score += 2;
    }
    if (Array.isArray(prefs.explicitNotes)) {
      for (const note of prefs.explicitNotes) {
        const words = String(note).toLowerCase().split(/\s+/).filter(w => w.length > 3);
        if (words.some(w => nameLower.includes(w))) score += 4;
      }
    }

    if (mood) {
      if (mood.includes('breakfast') && /(dosa|idli|vada|poha|paratha|tea|coffee|sandwich|omelette)/i.test(textLower)) score += 5;
      if (mood.includes('snack') && /(maggi|samosa|roll|fries|puff|sandwich|burger|momos)/i.test(textLower)) score += 5;
      if (mood.includes('sweet') && /(shake|ice cream|jamun|halwa|pastry|chocolate|lassi|cake)/i.test(textLower)) score += 5;
      if (mood.includes('spicy') && /(spicy|masala|chilli|schezwan|chole|biryani)/i.test(textLower)) score += 5;
      if (mood.includes('healthy') && /(salad|juice|fruit|thali|soup|paneer|idli)/i.test(textLower)) score += 5;
      if (mood.includes('quick') && (item.prepMinutes || 7) <= 7) score += 4;
    } else {
      if (hour >= 6 && hour < 11 && /(dosa|idli|poha|tea|coffee|paratha|sandwich)/i.test(textLower)) score += 2.5;
      if (hour >= 11 && hour < 15 && /(thali|meal|rice|biryani|chole|paneer|roti)/i.test(textLower)) score += 2.5;
      if (hour >= 15 && hour < 19 && /(maggi|coffee|tea|samosa|fries|sandwich|shake)/i.test(textLower)) score += 2.5;
    }

    const c = canteenMap.get(item.canteenId);
    if (c && c.isOpen === false) score -= 20;

    return { item, score, pastCount };
  });

  scored.sort((a, b) => b.score - a.score);

  const recommended = scored.slice(0, 6).map(({ item, pastCount }) => {
    const c = canteenMap.get(item.canteenId);
    return {
      id: item.id,
      itemId: item.id,
      name: item.name,
      price: item.price,
      priceFormatted: `₹${item.price}`,
      canteenId: item.canteenId,
      canteenName: c ? c.name : item.canteenId,
      imageUrl: item.imageUrl || '',
      prepTime: item.preparationTime || `${item.prepMinutes || 7} min`,
      rating: item.rating || 4.5,
      available: true,
      category: item.category || 'QUICK_ORDER',
      previouslyOrderedCount: pastCount,
    };
  });

  return {
    success: true,
    count: recommended.length,
    filtersApplied: {
      canteenId: canteenId || 'all',
      maxPrice: maxPrice || null,
      dietary: effectiveDietary,
      excludePrevious,
      mood: mood || null,
    },
    items: recommended,
  };
}

/**
 * Tool: initiate_checkout
 * Validates cart items, availability, canteen status, and returns trusted order summary (does NOT place order).
 */
async function executeInitiateCheckout(args = {}, authenticatedStudent = {}, requestContext = {}) {
  if (!authenticatedStudent?.isAuthenticated || !authenticatedStudent?.studentId || authenticatedStudent.studentId === 'guest_student') {
    return {
      success: false,
      authenticated: false,
      error: 'Please log in to your student account before checking out.',
    };
  }

  const cart = await findOrSeedStudentCart(authenticatedStudent, requestContext);
  if (!cart || cart.items.length === 0) {
    return {
      success: false,
      isEmpty: true,
      error: 'Your cart is currently empty. Add items before checking out.',
    };
  }

  const fulfillmentType = String(args.fulfillmentType || 'TAKEAWAY').toUpperCase() === 'DINE_IN' ? 'DINE_IN' : 'TAKEAWAY';
  const breakdown = await computeCartBreakdown(cart.items, cart.canteenId || requestContext.selectedCanteenId, fulfillmentType);

  if (!breakdown.isCanteenOpen) {
    return {
      success: false,
      canteenClosed: true,
      error: `${breakdown.canteenName} is currently closed and not accepting orders.`,
    };
  }

  if (breakdown.unavailableItems.length > 0) {
    return {
      success: false,
      unavailableItems: breakdown.unavailableItems,
      error: `Some items in your cart are currently unavailable: ${breakdown.unavailableItems.join(', ')}. Please remove them before checking out.`,
    };
  }

  return {
    success: true,
    readyForConfirmation: true,
    pickupTime: args.pickupTime || 'ASAP',
    checkoutSummary: {
      canteenId: breakdown.canteenId,
      canteenName: breakdown.canteenName,
      fulfillmentType: breakdown.fulfillmentType,
      pickupTime: args.pickupTime || 'ASAP',
      items: breakdown.items,
      itemsSubtotal: breakdown.itemsSubtotal,
      packagingCharge: breakdown.packagingCharge,
      taxAmount: breakdown.taxAmount,
      totalAmount: breakdown.totalAmount,
      totalFormatted: breakdown.totalFormatted,
    },
    message: `Order summary is ready for ${breakdown.canteenName} (${breakdown.fulfillmentType === 'DINE_IN' ? 'Dine-In' : 'Takeaway'}). Total payable: ₹${breakdown.totalAmount}. Please confirm to proceed to payment.`,
  };
}

// SECURE TOOL DISPATCHER

/**
 * Executes a requested tool securely after validating registration and user context.
 */
async function executeTool({ toolName, args = {}, authenticatedStudent = {}, requestContext = {} }) {
  const sanitizedName = String(toolName || '').trim();

  switch (sanitizedName) {
    case 'get_user_profile':
      return await executeGetUserProfile(authenticatedStudent);

    case 'get_order_status_summary':
      return await executeGetOrderStatusSummary(args, authenticatedStudent);

    case 'get_my_orders':
      return await executeGetMyOrders(args, authenticatedStudent);

    case 'get_order_tracking':
      return await executeGetOrderTracking(args, authenticatedStudent);

    case 'get_available_canteens':
      return await executeGetAvailableCanteens();

    case 'get_menu_items':
      return await executeGetMenuItems(args, requestContext);

    case 'get_canteen_details':
      return await executeGetCanteenDetails(args, requestContext);

    case 'get_popular_items':
      return await executeGetPopularItems(args, requestContext);

    case 'get_personalized_recommendations':
      return await executeGetPersonalizedRecommendations(args, authenticatedStudent, requestContext);

    case 'get_cart_details':
      return await executeGetCartDetails(args, authenticatedStudent, requestContext);

    case 'get_food_reviews':
      return await executeGetFoodReviews(args);

    case 'search_food_item':
      return await executeSearchFoodItem(args, requestContext);

    case 'get_favourite_items':
      return await executeGetFavouriteItems(args, authenticatedStudent);

    case 'get_recent_orders':
      return await executeGetRecentOrders(args, authenticatedStudent);

    case 'get_food_item_details':
      return await executeGetFoodItemDetails(args);

    case 'get_user_preferences':
      return await executeGetUserPreferences(authenticatedStudent);

    case 'save_user_preference':
      return await executeSaveUserPreference(args, authenticatedStudent);

    case 'manage_cart':
      return await executeManageCart(args, authenticatedStudent, requestContext);

    case 'initiate_checkout':
      return await executeInitiateCheckout(args, authenticatedStudent, requestContext);

    default:
      console.warn(`[AiToolsService] Unauthorized tool execution attempt: ${sanitizedName}`);
      return {
        success: false,
        error: `Tool "${sanitizedName}" is not registered or permitted in MunchMate backend.`,
      };
  }
}

module.exports = {
  TOOL_DECLARATIONS,
  executeTool,
  resolveStudentIdentities,
  buildOrderOwnershipFilter,
  getStatusExplanation,
  buildOrderTimeline,
  TERMINAL_STATUSES,
  executeSearchFoodItem,
  executeGetFavouriteItems,
  executeGetRecentOrders,
  executeManageCart,
  executeGetPopularItems,
  executeGetPersonalizedRecommendations,
  executeInitiateCheckout,
  executeGetCartDetails,
};
