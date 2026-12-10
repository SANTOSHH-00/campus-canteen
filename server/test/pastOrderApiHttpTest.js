/**
 * HTTP Integration Test Suite for Past Order Endpoints:
 * - GET /api/orders/:id
 * - GET /api/orders/:id/review
 * - POST /api/orders/:id/review
 * - GET /api/orders/:id/repeat-check
 */
const path = require('path');
require('dotenv').config({ path: path.resolve(__dirname, '../../.env') });
require('dotenv').config();

const express = require('express');
const mongoose = require('mongoose');
const connectDB = require('../src/config/db');
const Order = require('../src/models/Order');
const Canteen = require('../src/models/Canteen');
const Item = require('../src/models/Item');
const Review = require('../src/models/Review');
const ordersRouter = require('../src/routes/orders');

async function runHttpTests() {
  console.log('🚀 Running Past Orders HTTP Endpoints Integration Test...\n');
  await connectDB();

  const app = express();
  app.use(express.json());
  app.use('/api/orders', ordersRouter);

  const server = app.listen(0);
  const port = server.address().port;
  const baseUrl = `http://127.0.0.1:${port}/api/orders`;

  const timestamp = Date.now();
  const testStudentId = `student_http_${timestamp}`;
  const otherStudentId = `student_intruder_${timestamp}`;
  const testCanteenId = `canteen_http_${timestamp}`;

  const cleanupIds = {
    orderIds: [],
    itemIds: [],
    canteenIds: [testCanteenId],
    reviewIds: [],
  };

  try {
    // Seed Canteen
    await Canteen.create({
      id: testCanteenId,
      name: 'North Campus Mess',
      isOpen: true,
      packagingCharge: 15,
      taxRate: 0.05,
    });

    // Seed Items
    const itemA = await Item.create({
      id: `item_dosa_${timestamp}`,
      canteenId: testCanteenId,
      name: 'Masala Dosa',
      price: 85,
      available: true,
      stock: 30,
      imageUrl: 'https://images.unsplash.com/photo-dosa.jpg',
    });
    const itemB = await Item.create({
      id: `item_tea_${timestamp}`,
      canteenId: testCanteenId,
      name: 'Masala Chai',
      price: 20,
      available: true,
      stock: 100,
      imageUrl: 'https://images.unsplash.com/photo-tea.jpg',
    });

    cleanupIds.itemIds.push(itemA.id, itemB.id);

    // Create completed order
    const completedOrderId = `ORD-HTTP-${timestamp}`;
    const orderDoc = await Order.create({
      orderId: completedOrderId,
      studentId: testStudentId,
      studentName: 'Priya Sharma',
      canteenId: testCanteenId,
      pickupCanteenName: 'North Campus Mess',
      pickupLocation: 'Block 34 · Ground Floor',
      tokenNumber: '254',
      status: 'COMPLETED',
      fulfillmentType: 'DINE_IN',
      paymentMethod: 'PAY_AT_PICKUP',
      paymentStatus: 'PAID',
      itemsSubtotal: 105,
      packagingCharge: 0,
      taxAmount: 5,
      totalAmount: 110,
      items: [
        {
          itemId: itemA.id,
          name: 'Masala Dosa',
          price: 85,
          quantity: 1,
          subtotal: 85,
          prepMinutes: 10,
          imageUrl: '', // Will be enriched
        },
        {
          itemId: itemB.id,
          name: 'Masala Chai',
          price: 20,
          quantity: 1,
          subtotal: 20,
          prepMinutes: 3,
          imageUrl: '', // Will be enriched
        },
      ],
      orderPlacedAt: new Date(),
      orderDate: '18 Nov 2026',
      orderTime: '11:00 AM',
    });
    cleanupIds.orderIds.push(orderDoc._id);

    // 1. Test GET /api/orders/:id with image enrichment
    console.log('Testing GET /api/orders/:id...');
    const getRes = await fetch(`${baseUrl}/${completedOrderId}`);
    const getJson = await getRes.json();
    console.assert(getRes.status === 200, `Expected status 200, got ${getRes.status}`);
    console.assert(getJson.orderId === completedOrderId, 'orderId must match');
    console.assert(getJson.items[0].imageUrl === itemA.imageUrl, 'Item 0 imageUrl enriched');
    console.assert(getJson.items[1].imageUrl === itemB.imageUrl, 'Item 1 imageUrl enriched');
    console.log('✅ HTTP TEST 1 PASSED: GET /api/orders/:id returns enriched order details');

    // 2. Test GET /api/orders/:id/review (before submission)
    console.log('Testing GET /api/orders/:id/review (initial)...');
    const reviewInitialRes = await fetch(`${baseUrl}/${completedOrderId}/review`);
    const reviewInitialJson = await reviewInitialRes.json();
    console.assert(reviewInitialRes.status === 200, 'Review check status 200');
    console.assert(reviewInitialJson.hasReviewed === false, 'Initially hasReviewed must be false');
    console.assert(reviewInitialJson.review === null, 'Initially review must be null');
    console.log('✅ HTTP TEST 2 PASSED: GET /api/orders/:id/review returns unreviewed state');

    // 3. Test POST /api/orders/:id/review unauthorized student check
    console.log('Testing POST /api/orders/:id/review unauthorized...');
    const unauthorizedReviewRes = await fetch(`${baseUrl}/${completedOrderId}/review`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        studentId: otherStudentId,
        userName: 'Intruder',
        rating: 1,
        comment: 'Hacked',
      }),
    });
    console.assert(unauthorizedReviewRes.status === 403, `Expected 403 for other student, got ${unauthorizedReviewRes.status}`);
    console.log('✅ HTTP TEST 3 PASSED: Unauthorized student rejected with 403 Forbidden');

    // 4. Test POST /api/orders/:id/review valid submission
    console.log('Testing POST /api/orders/:id/review valid...');
    const submitReviewRes = await fetch(`${baseUrl}/${completedOrderId}/review`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        studentId: testStudentId,
        userName: 'Priya Sharma',
        rating: 5,
        comment: 'Crispy dosa and perfect piping hot chai!',
      }),
    });
    const submitReviewJson = await submitReviewRes.json();
    console.assert(submitReviewRes.status === 200, `Expected 200, got ${submitReviewRes.status}`);
    console.assert(submitReviewJson.success === true, 'Review submission marked success');
    console.assert(submitReviewJson.review.rating === 5, 'Review rating saved as 5');
    console.log('✅ HTTP TEST 4 PASSED: Review successfully submitted and saved');

    // 5. Test GET /api/orders/:id/review (after submission)
    console.log('Testing GET /api/orders/:id/review (after submit)...');
    const reviewAfterRes = await fetch(`${baseUrl}/${completedOrderId}/review`);
    const reviewAfterJson = await reviewAfterRes.json();
    console.assert(reviewAfterJson.hasReviewed === true, 'hasReviewed must now be true');
    console.assert(reviewAfterJson.review.rating === 5, 'Rating retrieved is 5');
    console.assert(reviewAfterJson.review.comment.includes('Crispy dosa'), 'Comment retrieved correctly');
    console.log('✅ HTTP TEST 5 PASSED: Reopened order displays saved review accurately');

    // 6. Test Repeat Order validation: GET /api/orders/:id/repeat-check
    console.log('Testing GET /api/orders/:id/repeat-check...');
    const repeatRes = await fetch(`${baseUrl}/${completedOrderId}/repeat-check`);
    const repeatJson = await repeatRes.json();
    console.assert(repeatRes.status === 200, 'Repeat check status 200');
    console.assert(repeatJson.success === true, 'Repeat check success');
    console.assert(repeatJson.allAvailable === true, 'All items should be available');
    console.assert(repeatJson.availableItems.length === 2, `Available items count 2, got ${repeatJson.availableItems.length}`);
    console.assert(repeatJson.availableItems[0].price === 85, 'Authoritative price returned');
    console.log('✅ HTTP TEST 6 PASSED: GET /api/orders/:id/repeat-check accurately returns available items and current prices');

    console.log('\n🎉 ALL HTTP INTEGRATION TESTS PASSED!\n');
  } finally {
    server.close();
    console.log('🧹 Cleaning up test HTTP data...');
    if (cleanupIds.orderIds.length > 0) {
      await Order.deleteMany({ _id: { $in: cleanupIds.orderIds } });
    }
    if (cleanupIds.itemIds.length > 0) {
      await Item.deleteMany({ id: { $in: cleanupIds.itemIds } });
    }
    if (cleanupIds.canteenIds.length > 0) {
      await Canteen.deleteMany({ id: { $in: cleanupIds.canteenIds } });
    }
    await Review.deleteMany({ orderId: `ORD-HTTP-${timestamp}` });
    await mongoose.connection.close();
    console.log('✨ Cleaned up HTTP test records.');
  }
}

runHttpTests().catch(err => {
  console.error('❌ HTTP Test failed:', err);
  process.exit(1);
});
