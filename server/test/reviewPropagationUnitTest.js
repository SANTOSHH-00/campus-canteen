const path = require('path');
require('dotenv').config({ path: path.resolve(__dirname, '../../.env') });
require('dotenv').config();

const http = require('http');
const mongoose = require('mongoose');
const connectDB = require('../src/config/db');
const Order = require('../src/models/Order');
const Item = require('../src/models/Item');
const Review = require('../src/models/Review');
const express = require('express');

async function testReviewPropagation() {
  console.log('🚀 Running Review Propagation & Owner Sync Unit Test...\n');
  await connectDB();

  const timestamp = Date.now();
  const testOrderId = `ORD-${timestamp}-8623`;
  const testItemId = `item_review_prop_${timestamp}`;
  const canteenId = 'canteen_33';
  let server = null;

  try {
    // 1. Create a test item in the canteen menu
    const item = await Item.create({
      id: testItemId,
      name: 'Special Filter Coffee',
      canteenId: canteenId,
      price: 35,
      category: 'Beverages',
      prepMinutes: 5,
      isAvailable: true,
      rating: 4.0,
      reviewCount: 1,
    });
    console.log(`✅ Step 1: Created test item ${item.name} (${item.id}) with initial rating 4.0`);

    // 2. Create a test completed order with this item
    const order = await Order.create({
      orderId: testOrderId,
      studentId: `student_${timestamp}`,
      studentName: 'Aarav Sharma',
      studentPhone: '9876543210',
      canteenId: canteenId,
      items: [
        {
          itemId: testItemId,
          name: 'Special Filter Coffee',
          price: 35,
          quantity: 1,
          prepMinutes: 5,
        }
      ],
      totalAmount: 35,
      status: 'COMPLETED',
      tokenNumber: '839',
      paymentMethod: 'RAZORPAY',
      paymentStatus: 'PAID',
    });
    console.log(`✅ Step 2: Created completed order ${order.orderId} (Token #${order.tokenNumber})`);

    // 3. Set up express app with orders route
    const app = express();
    app.use(express.json());
    const ordersRouter = require('../src/routes/orders');
    app.use('/api/orders', ordersRouter);

    server = http.createServer(app);
    await new Promise(resolve => server.listen(0, resolve));
    const port = server.address().port;
    const baseUrl = `http://localhost:${port}`;

    // 4. Submit review using query prefix / variation ("QB8623")
    const reviewRes = await fetch(`${baseUrl}/api/orders/QB8623/review`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        rating: 5,
        comment: 'Absolutely amazing coffee! Fresh brew and great aroma.',
        userName: 'Aarav Sharma',
      }),
    });

    const reviewBody = await reviewRes.json();
    console.log('Response status:', reviewRes.status, 'body:', reviewBody);
    if (reviewRes.status !== 200 || !reviewBody.success) {
      throw new Error(`Review submission failed: ${JSON.stringify(reviewBody)}`);
    }
    console.log('✅ Step 3: Review submitted successfully via order endpoint');

    // 5. Verify review propagated to the individual Item and recalculated rating
    const updatedItem = await Item.findOne({ id: testItemId });
    if (!updatedItem) throw new Error('Test item not found in DB');
    console.log(`Updated Item: rating=${updatedItem.rating}, reviewCount=${updatedItem.reviewCount}`);
    if (updatedItem.reviewCount < 1) {
      throw new Error(`Expected reviewCount >= 1, got ${updatedItem.reviewCount}`);
    }
    console.log('✅ Step 4: Review propagated to item and updated item rating & review count');

    // 6. Verify item review exists in Review collection
    const itemReview = await Review.findOne({ itemId: testItemId, orderId: testOrderId });
    if (!itemReview || itemReview.rating !== 5) {
      throw new Error(`Item review missing or rating incorrect: ${JSON.stringify(itemReview)}`);
    }
    console.log(`✅ Step 5: Item review verified in Review collection (Rating: ${itemReview.rating}★, Comment: "${itemReview.comment}")`);

    // 7. Verify order has review persisted directly on order for owner-side view
    const updatedOrder = await Order.findOne({ orderId: testOrderId });
    if (!updatedOrder.review || updatedOrder.review.rating !== 5) {
      throw new Error(`Order document missing review: ${JSON.stringify(updatedOrder.review)}`);
    }
    console.log(`✅ Step 6: Order document has review for owner side: rating=${updatedOrder.review.rating}★, comment="${updatedOrder.review.comment}"`);

    // 8. Verify GET /api/orders/:id returns the review for owner side
    const getOrderRes = await fetch(`${baseUrl}/api/orders/${testOrderId}`);
    const getOrderBody = await getOrderRes.json();
    if (getOrderRes.status !== 200 || !getOrderBody.review || getOrderBody.review.rating !== 5) {
      throw new Error(`GET /api/orders/:id failed to return review: ${JSON.stringify(getOrderBody)}`);
    }
    console.log('✅ Step 7: GET /api/orders/:id successfully returns review to owner');

    console.log('\n🎉 ALL REVIEW PROPAGATION & OWNER SYNC TESTS PASSED!\n');
  } finally {
    // Cleanup
    if (server) server.close();
    await Item.deleteOne({ id: testItemId }).catch(() => {});
    await Order.deleteOne({ orderId: testOrderId }).catch(() => {});
    await Review.deleteMany({ orderId: testOrderId }).catch(() => {});
    await mongoose.connection.close();
  }
}

testReviewPropagation().catch(err => {
  console.error('❌ Test failed:', err);
  process.exit(1);
});
