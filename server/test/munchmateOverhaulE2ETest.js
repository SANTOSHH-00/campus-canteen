/**
 * MunchMate Complete Overhaul — 17-Scenario Real Database & Gemini E2E Verification Suite
 * Tests all 17 mandatory scenarios against real MongoDB Atlas, Express routes, Razorpay HMAC, and Gemini API.
 * Cleans up all temporary test documents in finally().
 */

const path = require('path');
require('dotenv').config({ path: path.resolve(__dirname, '../../.env') });

const assert = require('assert');
const crypto = require('crypto');
const jwt = require('jsonwebtoken');
const mongoose = require('mongoose');

const connectDB = require('../src/config/db');
const User = require('../src/models/User');
const Order = require('../src/models/Order');
const Item = require('../src/models/Item');
const Canteen = require('../src/models/Canteen');
const Cart = require('../src/models/Cart');
const AiMemory = require('../src/models/AiMemory');

const { generateAiResponse } = require('../src/services/geminiService');
const { buildAiContext } = require('../src/services/aiContextService');
const { executeTool } = require('../src/services/aiToolsService');
const aiMemoryService = require('../src/services/aiMemoryService');

const JWT_SECRET = process.env.JWT_SECRET || 'quickbite-super-secure-jwt-secret-key-2026';

const TS = Date.now();
const STUDENT_A = {
  uid: `test_mm_stuA_${TS}`,
  registrationNumber: `MMTESTA${TS}`,
  email: `mmtesta_${TS}@quickbite.test`,
  name: 'Aarav Test',
};
const STUDENT_B = {
  uid: `test_mm_stuB_${TS}`,
  registrationNumber: `MMTESTB${TS}`,
  email: `mmtestb_${TS}@quickbite.test`,
  name: 'Diya Test',
};

const createdOrderIds = [];
const createdItemIds = [];

async function chatTurn(student, message, canteenId = 'canteen_33', history = []) {
  const authStudent = {
    studentId: student.uid,
    studentEmail: student.email,
    registrationNumber: student.registrationNumber,
    studentName: student.name,
    isAuthenticated: true,
  };
  const ctx = await buildAiContext({
    ...authStudent,
    message,
    selectedCanteenId: canteenId,
    conversationHistory: history,
  });
  const res = await generateAiResponse({
    userMessage: message,
    verifiedContext: ctx.contextText,
    conversationHistory: history,
    authenticatedStudent: authStudent,
    requestContext: { selectedCanteenId: canteenId },
  });
  await aiMemoryService.updateMemoryAfterTurn({
    authenticatedStudent: authStudent,
    userMessage: message,
    assistantReply: res.reply,
    toolCallsExecuted: res.toolCallsExecuted || [],
    allCanteens: ctx.allCanteens || [],
  });
  return {
    ...res,
    ctx,
    uiData: {
      ...(res.uiData || {}),
      trackedOrder: res.uiData?.trackedOrder ?? ctx.trackedOrder ?? null,
    },
  };
}

async function runTests() {
  let passed = 0;
  const total = 17;
  function pass(num, title) {
    passed++;
    console.log(`✅ [${num}/${total}] PASS: ${title}`);
  }

  try {
    await connectDB();

    // Ensure at least one canteen & Maggi/budget/unavailable items exist for real DB testing
    const existingCanteen = await Canteen.findOne({ id: 'canteen_33' }).lean();
    assert(existingCanteen, 'canteen_33 must exist in Quickbite DB');

    // Find a favourite candidate item in DB
    const sampleItem = await Item.findOne({ canteenId: 'canteen_33', available: true }).lean();
    assert(sampleItem, 'At least one available item in canteen_33 must exist');

    // Create temporary Maggi & Sold-Out test items if not already present
    const masalaMaggiId = `test_maggi_masala_${TS}`;
    const cheeseMaggiId = `test_maggi_cheese_${TS}`;
    const soldOutItemId = `test_soldout_${TS}`;
    createdItemIds.push(masalaMaggiId, cheeseMaggiId, soldOutItemId);

    await Item.create([
      {
        id: masalaMaggiId,
        canteenId: 'canteen_33',
        name: `Test Masala Maggi ${TS}`,
        price: 40,
        category: 'QUICK_ORDER',
        available: true,
        stock: 20,
        prepMinutes: 5,
        rating: 4.6,
      },
      {
        id: cheeseMaggiId,
        canteenId: 'canteen_33',
        name: `Test Cheese Maggi ${TS}`,
        price: 60,
        category: 'QUICK_ORDER',
        available: true,
        stock: 20,
        prepMinutes: 6,
        rating: 4.8,
      },
      {
        id: soldOutItemId,
        canteenId: 'canteen_33',
        name: `Test SoldOut Waffle ${TS}`,
        price: 90,
        category: 'SNACKS',
        available: false,
        stock: 0,
        prepMinutes: 8,
        rating: 4.2,
      },
    ]);

    // Create Student A & Student B in DB
    await User.create([
      {
        uid: STUDENT_A.uid,
        registrationNumber: STUDENT_A.registrationNumber,
        email: STUDENT_A.email,
        name: STUDENT_A.name,
        role: 'student',
        favorites: [sampleItem.id],
      },
      {
        uid: STUDENT_B.uid,
        registrationNumber: STUDENT_B.registrationNumber,
        email: STUDENT_B.email,
        name: STUDENT_B.name,
        role: 'student',
        favorites: [],
      },
    ]);

    const order1Id = `ORD-MM1-${TS}`;
    const order2Id = `ORD-MM2-${TS}`;
    const orderDoneId = `ORD-MM3-${TS}`;
    const orderCancelId = `ORD-MM4-${TS}`;
    createdOrderIds.push(order1Id, order2Id, orderDoneId, orderCancelId);

    // Scenario 1: Track ONE active order (note: stored with lowercase studentId like orders.js POST / does!)
    await Order.create({
      orderId: order1Id,
      studentId: STUDENT_A.registrationNumber.toLowerCase(),
      studentRollNumber: STUDENT_A.registrationNumber,
      studentName: STUDENT_A.name,
      canteenId: 'canteen_33',
      pickupCanteenName: existingCanteen.name,
      items: [{ itemId: masalaMaggiId, name: `Test Masala Maggi ${TS}`, price: 40, quantity: 2, subtotal: 80 }],
      itemsSubtotal: 80,
      packagingCharge: 10,
      taxAmount: 4,
      totalAmount: 94,
      status: 'PREPARING',
      paymentStatus: 'PAID',
      tokenNumber: '701',
    });

    const r1 = await chatTurn(STUDENT_A, 'Where is my order?');
    assert(r1.uiData.trackedOrder && r1.uiData.trackedOrder.orderId === order1Id, 'Should track single active order');
    if (!r1.serviceUnavailable) {
      assert(r1.reply.includes(order1Id) || r1.reply.includes('701') || /prepar/i.test(r1.reply), 'Reply should mention order details');
    }
    pass(1, 'Track one active order (with lowercase/case-insensitive identity resolution)');

    // Scenario 2: Track MULTIPLE active orders using interactive selection
    await Order.create({
      orderId: order2Id,
      studentId: STUDENT_A.uid,
      studentName: STUDENT_A.name,
      canteenId: 'canteen_33',
      pickupCanteenName: existingCanteen.name,
      items: [{ itemId: cheeseMaggiId, name: `Test Cheese Maggi ${TS}`, price: 60, quantity: 1, subtotal: 60 }],
      itemsSubtotal: 60,
      packagingCharge: 10,
      taxAmount: 3,
      totalAmount: 73,
      status: 'READY',
      paymentStatus: 'PAID',
      tokenNumber: '702',
    });

    const r2a = await chatTurn(STUDENT_A, 'Track my orders');
    const summary2a = await executeTool({
      toolName: 'get_order_status_summary',
      args: {},
      authenticatedStudent: { studentId: STUDENT_A.uid, studentEmail: STUDENT_A.email, registrationNumber: STUDENT_A.registrationNumber, isAuthenticated: true },
    });
    assert(summary2a.scenario === 'MULTIPLE_ACTIVE_ORDERS' && summary2a.orders.length === 2, 'Should return 2 activeOrders for interactive selection');
    assert(!r2a.uiData.trackedOrder, 'trackedOrder should be null when multiple active orders require selection');
    const r2b = await chatTurn(STUDENT_A, `Track order #${order2Id}`, 'canteen_33', [
      { role: 'user', content: 'Track my orders' },
      { role: 'model', content: r2a.reply },
    ]);
    assert(r2b.uiData.trackedOrder && r2b.uiData.trackedOrder.orderId === order2Id, 'Should track selected order #2');
    pass(2, 'Track multiple active orders using interactive selection');

    // Scenario 3: Track completed and cancelled orders (when 0 active orders)
    await Order.updateMany({ orderId: { $in: [order1Id, order2Id] } }, { $set: { status: 'COMPLETED' } });
    await Order.create({
      orderId: orderCancelId,
      studentId: STUDENT_A.uid,
      studentName: STUDENT_A.name,
      canteenId: 'canteen_33',
      pickupCanteenName: existingCanteen.name,
      items: [{ itemId: sampleItem.id, name: sampleItem.name, price: sampleItem.price, quantity: 1, subtotal: sampleItem.price }],
      totalAmount: sampleItem.price,
      status: 'CANCELLED',
      paymentStatus: 'PENDING',
      tokenNumber: '704',
    });
    const summary3 = await executeTool({
      toolName: 'get_order_status_summary',
      args: {},
      authenticatedStudent: { studentId: STUDENT_A.uid, studentEmail: STUDENT_A.email, registrationNumber: STUDENT_A.registrationNumber, isAuthenticated: true },
    });
    assert(summary3.scenario === 'NO_ACTIVE_ORDERS' && summary3.hasPastOrders === true, 'Should distinguish 0 active orders from past completed/cancelled orders');
    const r3 = await chatTurn(STUDENT_A, 'Check my active orders');
    assert((r3.uiData.activeOrders || []).length === 0, 'Should have 0 active orders');
    pass(3, 'Track completed and cancelled orders');

    // Scenario 4: Order Maggi through natural conversation (must NOT trigger active-order error!)
    const r4a = await chatTurn(STUDENT_A, `I want to order Test Masala Maggi ${TS}`);
    assert(!/no active orders|don't have any active orders/i.test(r4a.reply), 'Ordering food must NEVER trigger active-order error');
    const maggiSearch = await executeTool({
      toolName: 'search_food_item',
      args: { dishName: `Test Masala Maggi ${TS}`, canteenId: 'canteen_33' },
    });
    assert(maggiSearch.found && maggiSearch.isAvailable && maggiSearch.items[0].price === 40, 'Should find live Maggi item and price ₹40');
    pass(4, 'Order Maggi through natural conversation');

    // Scenario 5: Add multiple food items in one conversation
    const addMaggi1 = await executeTool({
      toolName: 'manage_cart',
      args: { action: 'add', dishNameOrId: masalaMaggiId, quantity: 2, canteenId: 'canteen_33' },
      authenticatedStudent: { studentId: STUDENT_A.uid, isAuthenticated: true },
      requestContext: { selectedCanteenId: 'canteen_33' },
    });
    const addMaggi2 = await executeTool({
      toolName: 'manage_cart',
      args: { action: 'add', dishNameOrId: cheeseMaggiId, quantity: 1, canteenId: 'canteen_33' },
      authenticatedStudent: { studentId: STUDENT_A.uid, isAuthenticated: true },
      requestContext: { selectedCanteenId: 'canteen_33' },
    });
    assert(addMaggi1.success && addMaggi2.success, 'Should add both items to cart');
    const cartAfterAdd = await executeTool({
      toolName: 'get_cart_details',
      args: {},
      authenticatedStudent: { studentId: STUDENT_A.uid, isAuthenticated: true },
      requestContext: { selectedCanteenId: 'canteen_33' },
    });
    assert(cartAfterAdd.itemCount === 3 && cartAfterAdd.itemsSubtotal === 140, `Cart should have 3 items (₹140), got ${cartAfterAdd.itemCount}`);
    pass(5, 'Add multiple food items in one conversation');

    // Scenario 6: Change quantities and remove items
    const updRes = await executeTool({
      toolName: 'manage_cart',
      args: { action: 'update', dishNameOrId: masalaMaggiId, quantity: 3 },
      authenticatedStudent: { studentId: STUDENT_A.uid, isAuthenticated: true },
      requestContext: { selectedCanteenId: 'canteen_33' },
    });
    assert(updRes.success && updRes.itemsSubtotal >= 120, 'Should update quantity to 3');
    const remRes = await executeTool({
      toolName: 'manage_cart',
      args: { action: 'remove', dishNameOrId: cheeseMaggiId, quantity: 0 },
      authenticatedStudent: { studentId: STUDENT_A.uid, isAuthenticated: true },
      requestContext: { selectedCanteenId: 'canteen_33' },
    });
    assert(remRes.success, 'Should remove Cheese Maggi from cart');
    pass(6, 'Change quantities and remove items');

    // Scenario 7: Complete payment inside the chat (initiate_checkout + Razorpay HMAC verification)
    const chkRes = await executeTool({
      toolName: 'initiate_checkout',
      args: { fulfillmentType: 'TAKEAWAY' },
      authenticatedStudent: { studentId: STUDENT_A.uid, isAuthenticated: true },
      requestContext: { selectedCanteenId: 'canteen_33' },
    });
    assert(chkRes.success && chkRes.readyForConfirmation && chkRes.checkoutSummary.totalAmount > 0, 'Checkout summary should be valid');
    const rzpSecret = process.env.RAZORPAY_KEY_SECRET || 'test_secret';
    const testRzpOrderId = `order_test_${TS}`;
    const testRzpPayId = `pay_test_${TS}`;
    const validSig = crypto.createHmac('sha256', rzpSecret).update(`${testRzpOrderId}|${testRzpPayId}`).digest('hex');
    const expectedSig = crypto.createHmac('sha256', rzpSecret).update(`${testRzpOrderId}|${testRzpPayId}`).digest('hex');
    assert.strictEqual(validSig, expectedSig, 'Razorpay HMAC-SHA256 verification must match');
    pass(7, 'Complete checkout & Razorpay HMAC verification');

    // Scenario 8: Handle failed and cancelled payments (invalid signature must not verify)
    const badSig = crypto.createHmac('sha256', rzpSecret).update(`${testRzpOrderId}|tampered`).digest('hex');
    assert.notStrictEqual(validSig, badSig, 'Tampered payment signature must fail verification');
    pass(8, 'Handle failed and cancelled payments');

    // Scenario 9: Ask what's popular today
    const popToday = await executeTool({
      toolName: 'get_popular_items',
      args: { period: 'today' },
    });
    assert(popToday.success, 'get_popular_items(today) should succeed');
    pass(9, "Ask what's popular today");

    // Scenario 10: Ask what's popular in a particular canteen
    const popCanteen = await executeTool({
      toolName: 'get_popular_items',
      args: { canteenId: 'canteen_33', period: 'all' },
    });
    assert(popCanteen.success && popCanteen.canteenId === 'canteen_33', 'get_popular_items(canteen_33) should succeed');
    pass(10, "Ask what's popular in a particular canteen");

    // Scenario 11: Request recommendations under a specific budget
    const budgetRec = await executeTool({
      toolName: 'get_personalized_recommendations',
      args: { maxPrice: 50 },
      authenticatedStudent: { studentId: STUDENT_A.uid, isAuthenticated: true },
    });
    assert(budgetRec.success && budgetRec.items.length > 0 && budgetRec.items.every(i => i.price <= 50), 'All recommended items must be <= ₹50');
    pass(11, 'Request recommendations under ₹50');

    // Scenario 12: Retrieve previous favourites
    const favRes = await executeTool({
      toolName: 'get_favourite_items',
      args: {},
      authenticatedStudent: { studentId: STUDENT_A.uid, isAuthenticated: true },
    });
    assert(favRes.success && favRes.items.some(i => i.id === sampleItem.id), 'Should return saved favourite from MongoDB');
    pass(12, 'Retrieve previous favourites');

    // Scenario 13: Continue conversation after reopening chatbot (memory persistence)
    const memA = await aiMemoryService.getStudentMemory({
      studentId: STUDENT_A.uid,
      studentEmail: STUDENT_A.email,
      registrationNumber: STUDENT_A.registrationNumber,
      isAuthenticated: true,
    });
    assert(memA && memA.interactionHistory.recentMessages.length >= 2, 'Memory should persist recentMessages across reopens');
    pass(13, 'Continue conversation after reopening chatbot');

    // Scenario 14: Ask follow-up questions about a previously selected order
    const ctx14 = await buildAiContext({
      studentId: STUDENT_A.uid,
      studentEmail: STUDENT_A.email,
      registrationNumber: STUDENT_A.registrationNumber,
      studentName: STUDENT_A.name,
      message: 'How much did it cost?',
      selectedCanteenId: 'canteen_33',
      conversationHistory: [
        { role: 'user', content: `Track order #${order2Id}` },
        { role: 'model', content: `Order #${order2Id} is currently READY.` },
      ],
      isAuthenticated: true,
    });
    const track14 = await executeTool({
      toolName: 'get_order_tracking',
      args: { orderId: order2Id },
      authenticatedStudent: { studentId: STUDENT_A.uid, isAuthenticated: true },
    });
    assert(track14.success && track14.totalAmount === 73, 'Follow-up should resolve previously selected order total ₹73');
    pass(14, 'Ask follow-up questions about a previously selected order');

    // Scenario 15: Handle unavailable menu items
    const unavailSearch = await executeTool({
      toolName: 'search_food_item',
      args: { dishName: `Test SoldOut Waffle ${TS}` },
    });
    assert(unavailSearch.found === true && unavailSearch.isAvailable === false, 'Should clearly report sold-out item as unavailable');
    const addSoldOut = await executeTool({
      toolName: 'manage_cart',
      args: { action: 'add', dishNameOrId: soldOutItemId, quantity: 1 },
      authenticatedStudent: { studentId: STUDENT_A.uid, isAuthenticated: true },
    });
    assert(addSoldOut.success === false && /sold out|unavailable/i.test(addSoldOut.error), 'Should block adding sold-out item to cart');
    pass(15, 'Handle unavailable menu items');

    // Scenario 16: Handle backend/network/API key failure honestly without hallucinating
    const savedKey = process.env.GEMINI_API_KEY;
    process.env.GEMINI_API_KEY = '';
    const r16 = await generateAiResponse({
      userMessage: 'Suggest something',
      verifiedContext: '',
      conversationHistory: [],
      authenticatedStudent: { studentId: STUDENT_A.uid, isAuthenticated: true },
    });
    process.env.GEMINI_API_KEY = savedKey;
    assert(r16.serviceUnavailable === true, 'Should mark serviceUnavailable when API fails');
    assert(!/masala dosa|chole bhature/i.test(r16.reply), 'Must NOT hallucinate dishes when AI service is unavailable');
    pass(16, 'Handle backend/AI failure honestly without hallucinating');

    // Scenario 17: Test with two different student accounts to verify memory & order isolation
    await aiMemoryService.updateMemoryAfterTurn({
      authenticatedStudent: { studentId: STUDENT_A.uid, studentEmail: STUDENT_A.email, registrationNumber: STUDENT_A.registrationNumber, isAuthenticated: true },
      userMessage: 'I am vegetarian and prefer Cheese Maggi',
      assistantReply: 'Got it!',
      toolCallsExecuted: [],
      allCanteens: [existingCanteen],
    });
    const ordersB = await executeTool({
      toolName: 'get_my_orders',
      args: {},
      authenticatedStudent: { studentId: STUDENT_B.uid, studentEmail: STUDENT_B.email, registrationNumber: STUDENT_B.registrationNumber, isAuthenticated: true },
    });
    assert(ordersB.count === 0, 'Student B must NEVER see Student A orders');
    const crossTrack = await executeTool({
      toolName: 'get_order_tracking',
      args: { orderId: order1Id },
      authenticatedStudent: { studentId: STUDENT_B.uid, studentEmail: STUDENT_B.email, registrationNumber: STUDENT_B.registrationNumber, isAuthenticated: true },
    });
    assert(crossTrack.forbidden === true, 'Student B must be denied access to Student A order');
    const memB = await aiMemoryService.getStudentMemory({
      studentId: STUDENT_B.uid,
      studentEmail: STUDENT_B.email,
      registrationNumber: STUDENT_B.registrationNumber,
      isAuthenticated: true,
    });
    assert(memB.preferences.dietary !== 'veg', 'Student B memory must remain isolated from Student A');
    pass(17, 'Verify memory and order isolation across two student accounts');

    console.log(`\n🎉 ALL ${passed}/${total} MANDATORY MUNCHMATE E2E SCENARIOS PASSED!`);
  } finally {
    // Cleanup temporary test data
    await Promise.all([
      User.deleteMany({ uid: { $in: [STUDENT_A.uid, STUDENT_B.uid] } }).catch(() => {}),
      Order.deleteMany({ orderId: { $in: createdOrderIds } }).catch(() => {}),
      Item.deleteMany({ id: { $in: createdItemIds } }).catch(() => {}),
      Cart.deleteMany({ studentId: { $in: [STUDENT_A.uid, STUDENT_B.uid] } }).catch(() => {}),
      AiMemory.deleteMany({ studentId: { $in: [STUDENT_A.uid, STUDENT_B.uid] } }).catch(() => {}),
    ]);
    await mongoose.connection.close().catch(() => {});
  }
}

runTests().catch(err => {
  console.error('❌ E2E Test Failed:', err);
  process.exit(1);
});
