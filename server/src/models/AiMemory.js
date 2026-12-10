const mongoose = require('mongoose');

const recentMessageSchema = new mongoose.Schema(
  {
    role: { type: String, enum: ['user', 'model'], required: true },
    content: { type: String, required: true },
    timestamp: { type: Date, default: Date.now },
  },
  { _id: false }
);

const aiMemorySchema = new mongoose.Schema(
  {
    studentId: { type: String, required: true, unique: true, index: true },
    studentIdentities: { type: [String], default: [], index: true },
    preferences: {
      dietary: {
        type: String,
        enum: ['veg', 'non-veg', 'eggetarian', 'unknown'],
        default: 'unknown',
      },
      spiceLevel: {
        type: String,
        enum: ['no-spicy', 'mild', 'medium', 'spicy', 'unknown'],
        default: 'unknown',
      },
      dislikedItems: { type: [String], default: [] },
      likedCategories: { type: [String], default: [] },
      explicitNotes: { type: [String], default: [] },
      preferredCanteenId: { type: String, default: '' },
      preferredCanteenName: { type: String, default: '' },
    },
    interactionHistory: {
      discussedItems: { type: [String], default: [] },
      frequentTopics: { type: [String], default: [] },
      selectedRecommendations: { type: [String], default: [] },
      conversationSummary: { type: String, default: '' },
      recentMessages: { type: [recentMessageSchema], default: [] },
    },
    lastInteractionAt: { type: Date, default: Date.now },
  },
  { timestamps: true }
);

module.exports = mongoose.model('AiMemory', aiMemorySchema);
