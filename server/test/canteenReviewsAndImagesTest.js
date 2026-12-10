const path = require('path');
require('dotenv').config({ path: path.resolve(__dirname, '../../.env') });
require('dotenv').config();

const http = require('http');
const mongoose = require('mongoose');
const express = require('express');
const connectDB = require('../src/config/db');
const Order = require('../src/models/Order');
const Item = require('../src/models/Item');
const Review = require('../src/models/Review');
const Canteen = require('../src/models/Canteen');

async function runTests() {
  console.log('Running Canteen Reviews, Order Snapshot Images & Isolation Tests...\n');
  await connectDB();

  const ts = Date.now();
  const canteenA = `canteen_test_a_${ts}`;
  const canteenB = `canteen_test_b_${ts}`;
  const itemA1 = `item_a1_${ts}`;
  const itemA2 = `item_a2_${ts}`;
  const studentId = `student_test_${ts}`;
  const otherStudentId = `student_other_${ts}`;
  const orderId = `ORD-${ts}-9999`;
  const testImageUrl1 = 'https://res.cloudinary.com/demo/image/upload/sample.jpg';
  const testImageUrl2 = 'https://res.cloudinary.com/demo/image/upload/coffee.jpg';

  let server = null;

  try {
    // 1. Seed two canteens and two items with imageUrl
    await Canteen.create([
      { id: canteenA, name: 'Test Canteen A', isOpen: true },
      { id: canteenB, name: 'Test Canteen B', isOpen: true },
    ]);
    await Item.create([
      { id: itemA1, name: 'Paneer Roll', canteenId: canteenA, price: 80, category: 'Snacks', imageUrl: testImageUrl1, available: true },
      { id: itemA2, name: 'Cold Coffee', canteenId: canteenA, price: 50, category: 'Beverages', imageUrl: testImageUrl2, available: true },
    ]);

    const app = express();
    app.use(express.json());
    app.use('/api/orders', require('../src/routes/orders'));
    app.use('/api/canteens', require('../src/routes/canteens'));

    server = http.createServer(app);
    await new Promise(resolve => server.listen(0, resolve));
    const baseUrl = `http://localhost:${server.address().port}`;

    // 2. Place order WITHOUT sending imageUrl from client -> backend must snapshot imageUrl from Item
    const placeRes = await fetch(`${baseUrl}/api/orders`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        orderId,
        studentId,
        studentName: 'Test Student',
        canteenId: canteenA,
        items: [
          { itemId: itemA1, name: 'Paneer Roll', price: 80, quantity: 1 },
          { itemId: itemA2, name: 'Cold Coffee', price: 50, quantity: 2 },
        ],
        paymentMethod: 'PAY_AT_PICKUP',
      }),
    });
    const placedOrder = await placeRes.json();
    if (placeRes.status !== 201) {
      throw new Error(`Order creation failed (${placeRes.status}): ${JSON.stringify(placedOrder)}`);
    }
    if (placedOrder.items[0].imageUrl !== testImageUrl1 || placedOrder.items[1].imageUrl !== testImageUrl2) {
      throw new Error(`Order snapshot did not preserve imageUrls: ${JSON.stringify(placedOrder.items)}`);
    }
    console.log('1. Order creation snapshot preserved both item imageUrls.');

    // 3. Update/remove menu items and verify existing order still keeps its snapshot images
    await Item.updateOne({ id: itemA1 }, { $set: { imageUrl: 'https://example.com/changed.jpg' } });
    await Item.deleteOne({ id: itemA2 });
    const canteenOrdersRes = await fetch(`${baseUrl}/api/orders/canteen/${canteenA}`);
    const canteenOrders = await canteenOrdersRes.json();
    const fetchedOrder = canteenOrders.find(o => o.orderId === orderId);
    if (!fetchedOrder || fetchedOrder.items[0].imageUrl !== testImageUrl1 || fetchedOrder.items[1].imageUrl !== testImageUrl2) {
      throw new Error(`Order snapshot images changed after menu update/delete: ${JSON.stringify(fetchedOrder?.items)}`);
    }
    console.log('2. Order snapshot images remained intact after menu item update & deletion.');

    // 4. Reject review on non-completed order
    const earlyRevRes = await fetch(`${baseUrl}/api/orders/${orderId}/review`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ studentId, rating: 5, comment: 'Too early' }),
    });
    if (earlyRevRes.status !== 400) {
      throw new Error(`Expected 400 for non-completed order review, got ${earlyRevRes.status}`);
    }
    console.log('3. Non-completed order review rejected with 400.');

    // Mark order COMPLETED
    await Order.updateOne({ orderId }, { $set: { status: 'COMPLETED' } });

    // 5. Reject review from different student
    const wrongStudentRes = await fetch(`${baseUrl}/api/orders/${orderId}/review`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ studentId: otherStudentId, rating: 5, comment: 'Not mine' }),
    });
    if (wrongStudentRes.status !== 403) {
      throw new Error(`Expected 403 for wrong student review, got ${wrongStudentRes.status}`);
    }
    console.log('4. Unauthorized student review rejected with 403.');

    // 6. Submit valid review
    const revRes = await fetch(`${baseUrl}/api/orders/${orderId}/review`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        studentId,
        userName: 'Test Student',
        rating: 4,
        comment: 'Great roll and cold coffee!',
      }),
    });
    const revBody = await revRes.json();
    if (revRes.status !== 200 || !revBody.success) {
      throw new Error(`Review submission failed: ${JSON.stringify(revBody)}`);
    }
    console.log('5. Completed order review submitted and saved to MongoDB.');

    // 7. Duplicate submission with allowEdit: false returns 409
    const dupRes = await fetch(`${baseUrl}/api/orders/${orderId}/review`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        studentId,
        rating: 5,
        comment: 'Duplicate',
        allowEdit: false,
      }),
    });
    if (dupRes.status !== 409) {
      throw new Error(`Expected 409 for duplicate review with allowEdit=false, got ${dupRes.status}`);
    }
    console.log('6. Duplicate review submission handled with 409.');

    // 8. Verify Canteen A sees the review & Canteen B does NOT
    const canteenARevsRes = await fetch(`${baseUrl}/api/canteens/${canteenA}/reviews`);
    const canteenARevs = await canteenARevsRes.json();
    if (canteenARevs.totalReviews !== 1 || canteenARevs.averageRating !== 4 || canteenARevs.reviews[0].items.length !== 2) {
      throw new Error(`Canteen A reviews mismatch: ${JSON.stringify(canteenARevs)}`);
    }
    const canteenBRevsRes = await fetch(`${baseUrl}/api/canteens/${canteenB}/reviews`);
    const canteenBRevs = await canteenBRevsRes.json();
    if (canteenBRevs.totalReviews !== 0 || canteenBRevs.reviews.length !== 0) {
      throw new Error(`Canteen B leaked Canteen A reviews: ${JSON.stringify(canteenBRevs)}`);
    }
    console.log('7. Canteen-wise review isolation verified (Canteen A has 1, Canteen B has 0).');

    console.log('\nALL BACKEND CHECKS PASSED!');
  } finally {
    if (server) server.close();
    await Order.deleteMany({ orderId });
    await Item.deleteMany({ id: { $in: [itemA1, itemA2] } });
    await Review.deleteMany({ orderId });
    await Canteen.deleteMany({ id: { $in: [canteenA, canteenB] } });
    await mongoose.connection.close();
  }
}

runTests().catch(err => {
  console.error('TEST FAILED:', err);
  process.exit(1);
});
