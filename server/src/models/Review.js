const mongoose = require('mongoose');

const reviewItemSnapshotSchema = new mongoose.Schema(
  {
    itemId: { type: String, default: '' },
    name: { type: String, default: '' },
    quantity: { type: Number, default: 1 },
    price: { type: Number, default: 0 },
    imageUrl: { type: String, default: '' },
  },
  { _id: false }
);

const reviewSchema = new mongoose.Schema(
  {
    id: { type: String, required: true, unique: true, index: true },
    itemId: { type: String, default: '', index: true },
    orderId: { type: String, default: '', index: true },
    canteenId: { type: String, required: true, index: true },
    studentId: { type: String, default: '', index: true },
    userId: { type: String, default: '', index: true },
    userName: { type: String, default: 'Campus Foodie' },
    items: { type: [reviewItemSnapshotSchema], default: [] },
    rating: { type: Number, required: true, min: 1, max: 5 },
    comment: { type: String, default: '' },
    reviewText: { type: String, default: '' },
    isOrderReview: { type: Boolean, default: false, index: true },
    createdAt: { type: Date, default: Date.now },
  },
  { timestamps: true }
);

reviewSchema.index({ orderId: 1, userId: 1 });
reviewSchema.index({ orderId: 1, isOrderReview: 1 });
reviewSchema.index({ canteenId: 1, isOrderReview: 1, createdAt: -1 });
reviewSchema.index({ itemId: 1, createdAt: -1 });

module.exports = mongoose.model('Review', reviewSchema);


