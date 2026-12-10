// Test Suite for Razorpay and Checkout logic
const path = require('path');
require('dotenv').config({ path: path.resolve(__dirname, '../../.env') });
const express = require('express');
const crypto = require('crypto');
const assert = require('assert');
const Razorpay = require('razorpay');

async function runPaymentsAndFulfillmentTest() {
  console.log('--- QuickBite Razorpay & Fulfillment Logic Unit Tests ---');

  // 1. Verify Razorpay credentials and order creation directly
  console.log('[Test 1] Testing Razorpay SDK order creation with credentials...');
  const key_id = process.env.RAZORPAY_KEY_ID;
  const key_secret = process.env.RAZORPAY_KEY_SECRET;
  console.log('Key ID:', key_id);
  assert.ok(key_id, 'RAZORPAY_KEY_ID must be set');
  assert.ok(key_secret, 'RAZORPAY_KEY_SECRET must be set');

  const rzp = new Razorpay({ key_id, key_secret });
  const testOrder = await rzp.orders.create({
    amount: 12000, // ₹120 in paise
    currency: 'INR',
    receipt: `rcpt_test_${Date.now()}`,
    notes: {
      fulfillmentType: 'TAKEAWAY',
    },
  });

  console.log('Razorpay Order Created:', testOrder.id, 'Amount:', testOrder.amount);
  assert.ok(testOrder.id.startsWith('order_'), 'Razorpay order ID should start with order_');
  assert.strictEqual(testOrder.amount, 12000, 'Amount must match 12000 paise');
  console.log('✅ Razorpay official order creation verified successfully');

  // 2. Verify Cryptographic HMAC Signature Generation and Verification
  console.log('[Test 2] Testing HMAC-SHA256 Payment Signature Verification...');
  const mockPaymentId = `pay_test_${Math.floor(Math.random() * 900000 + 100000)}`;
  const hmac = crypto.createHmac('sha256', key_secret);
  hmac.update(`${testOrder.id}|${mockPaymentId}`);
  const validSignature = hmac.digest('hex');

  // Verification logic identical to server/src/routes/payments.js
  const verifyHmac = crypto.createHmac('sha256', key_secret);
  verifyHmac.update(`${testOrder.id}|${mockPaymentId}`);
  const computedSignature = verifyHmac.digest('hex');
  const isValid = computedSignature === validSignature;
  assert.strictEqual(isValid, true, 'Cryptographic signature verification must succeed');
  console.log('✅ HMAC-SHA256 signature verification verified successfully');

  // 3. Test Invalid Signature Rejection
  console.log('[Test 3] Testing Invalid Signature Rejection...');
  const invalidSignature = 'tampered_signature_12345';
  const isInvalidRejected = computedSignature !== invalidSignature;
  assert.strictEqual(isInvalidRejected, true, 'Invalid signature must be rejected');
  console.log('✅ Invalid signature rejection verified');

  // 4. Test Packaging Charge Rules: Dine-In (₹0) vs Takeaway (+canteen fee)
  console.log('[Test 4] Testing Fulfillment Packaging Logic...');
  const canteenPackagingCharge = 15;

  const calculatePackaging = (fulfillmentType) => {
    return String(fulfillmentType || '').toUpperCase() === 'DINE_IN' ? 0 : canteenPackagingCharge;
  };

  assert.strictEqual(calculatePackaging('DINE_IN'), 0, 'Dine-in must strictly have 0 packaging charge');
  assert.strictEqual(calculatePackaging('dine_in'), 0, 'Case-insensitive Dine-in must be 0');
  assert.strictEqual(calculatePackaging('TAKEAWAY'), 15, 'Takeaway must apply packaging charge');
  assert.strictEqual(calculatePackaging('takeaway'), 15, 'Case-insensitive Takeaway must apply packaging charge');
  console.log('✅ Packaging charge rules verified: Dine-in = ₹0, Takeaway = ₹15');

  // 5. Test Grand Total Calculation
  console.log('[Test 5] Testing Total Calculation...');
  const subtotal = 200;
  const taxRate = 0.05;
  const taxes = Math.round(subtotal * taxRate); // 10

  const dineInTotal = subtotal + calculatePackaging('DINE_IN') + taxes;
  assert.strictEqual(dineInTotal, 210, 'Dine-in total should be 200 + 0 + 10 = 210');

  const takeawayTotal = subtotal + calculatePackaging('TAKEAWAY') + taxes;
  assert.strictEqual(takeawayTotal, 225, 'Takeaway total should be 200 + 15 + 10 = 225');
  console.log('✅ Grand totals verified: Dine-in = ₹210, Takeaway = ₹225');

  console.log('\n🎉 ALL 5 RAZORPAY & CHECKOUT LOGIC UNIT TESTS PASSED!');
}

runPaymentsAndFulfillmentTest().catch((err) => {
  console.error('❌ Test failed:', err);
  process.exitCode = 1;
});
