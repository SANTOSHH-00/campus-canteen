// Canteen Management Routes: Canteen directory, operational status, and timing updates
const express = require('express');
const router = express.Router();
const Canteen = require('../models/Canteen');
const Review = require('../models/Review');
const Order = require('../models/Order');

// GET /api/canteens - List all canteens
router.get('/', async (req, res) => {
  try {
    const canteens = await Canteen.find({}).lean();
    res.json(canteens);
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// GET /api/canteens/:id - Get single canteen
router.get('/:id', async (req, res) => {
  try {
    const canteen = await Canteen.findOne({ id: req.params.id }).lean();
    if (!canteen) {
      return res.status(404).json({ error: 'Canteen not found' });
    }
    res.json(canteen);
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// POST /api/canteens - Create or upsert canteen
router.post('/', async (req, res) => {
  try {
    const canteenData = req.body;
    const canteen = await Canteen.findOneAndUpdate(
      { id: canteenData.id },
      canteenData,
      { upsert: true, new: true }
    );
    res.status(201).json(canteen);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

// PATCH /api/canteens/:id/status - Toggle open/closed status
router.patch('/:id/status', async (req, res) => {
  try {
    const { isOpen, closeReason } = req.body;
    const update = { isOpen };
    if (closeReason !== undefined) update.closeReason = closeReason;
    const updated = await Canteen.findOneAndUpdate(
      { id: req.params.id },
      { $set: update },
      { new: true }
    );
    if (!updated) return res.status(404).json({ error: 'Canteen not found' });
    res.json(updated);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

// PATCH /api/canteens/:id/profile - Update image or timings
router.patch('/:id/profile', async (req, res) => {
  try {
    const { imageUrl, timings, isOpen, closeReason } = req.body;
    const update = {};
    if (imageUrl !== undefined) update.imageUrl = imageUrl;
    if (timings !== undefined) update.timings = timings;
    if (isOpen !== undefined) update.isOpen = isOpen;
    if (closeReason !== undefined) update.closeReason = closeReason;

    const updated = await Canteen.findOneAndUpdate(
      { id: req.params.id },
      { $set: update },
      { new: true }
    );
    if (!updated) return res.status(404).json({ error: 'Canteen not found' });
    res.json(updated);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

// GET /api/canteens/:id/reviews - Get canteen-specific order reviews, average rating, and breakdown
router.get('/:id/reviews', async (req, res) => {
  try {
    const canteenId = String(req.params.id || '').trim();
    const canteen = await Canteen.findOne({ id: canteenId }).lean();
    if (!canteen) {
      return res.status(404).json({ error: 'Canteen not found' });
    }

    // 1. Fetch order-level reviews for this canteen
    const orderReviews = await Review.find({
      canteenId,
      isOrderReview: true,
    })
      .sort({ createdAt: -1 })
      .lean();

    const byOrderId = new Map();
    for (const r of orderReviews) {
      if (r.orderId && !byOrderId.has(r.orderId)) {
        byOrderId.set(r.orderId, {
          id: r.id,
          orderId: r.orderId,
          canteenId: r.canteenId,
          studentId: r.studentId || r.userId || '',
          userName: r.userName || 'Student',
          rating: Number(r.rating) || 5,
          comment: r.reviewText || r.comment || '',
          reviewText: r.reviewText || r.comment || '',
          items: Array.isArray(r.items) ? r.items : [],
          createdAt: r.createdAt || r.updatedAt,
          updatedAt: r.updatedAt || r.createdAt,
        });
      }
    }

    // 2. Include any legacy orders in this canteen that have embedded review without isOrderReview flag
    const reviewedOrders = await Order.find({
      canteenId,
      review: { $ne: null },
    })
      .select('orderId canteenId studentId studentName items review createdAt updatedAt')
      .sort({ createdAt: -1 })
      .lean();

    for (const ord of reviewedOrders) {
      if (!ord.orderId || byOrderId.has(ord.orderId) || !ord.review) continue;
      byOrderId.set(ord.orderId, {
        id: ord.review.reviewId || `ord_rev_${ord.orderId}`,
        orderId: ord.orderId,
        canteenId: ord.canteenId,
        studentId: ord.review.studentId || ord.studentId || '',
        userName: ord.review.userName || ord.studentName || 'Student',
        rating: Number(ord.review.rating) || 5,
        comment: ord.review.reviewText || ord.review.comment || '',
        reviewText: ord.review.reviewText || ord.review.comment || '',
        items: Array.isArray(ord.review.items) && ord.review.items.length > 0
          ? ord.review.items
          : (Array.isArray(ord.items) ? ord.items.map(it => ({
              itemId: it.itemId || '',
              name: it.name || '',
              quantity: it.quantity || 1,
              price: it.price || 0,
              imageUrl: it.imageUrl || '',
            })) : []),
        createdAt: ord.review.createdAt || ord.updatedAt || ord.createdAt,
        updatedAt: ord.review.updatedAt || ord.review.createdAt || ord.updatedAt,
      });
    }

    const reviews = Array.from(byOrderId.values()).sort(
      (a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime()
    );

    const totalReviews = reviews.length;
    const averageRating = totalReviews > 0
      ? Math.round((reviews.reduce((sum, r) => sum + (Number(r.rating) || 0), 0) / totalReviews) * 10) / 10
      : 0;

    const ratingBreakdown = { 5: 0, 4: 0, 3: 0, 2: 0, 1: 0 };
    for (const r of reviews) {
      const star = Math.max(1, Math.min(5, Math.round(Number(r.rating) || 5)));
      ratingBreakdown[star] = (ratingBreakdown[star] || 0) + 1;
    }

    // Keep canteen aggregate in sync
    await Canteen.updateOne(
      { id: canteenId },
      { $set: { averageRating, reviewCount: totalReviews } }
    ).catch(() => {});

    res.json({
      success: true,
      canteenId,
      canteenName: canteen.name || '',
      averageRating,
      totalReviews,
      ratingBreakdown,
      reviews,
    });
  } catch (err) {
    console.error('[Canteens] Error fetching canteen reviews:', err);
    res.status(500).json({ error: err.message });
  }
});

module.exports = router;
