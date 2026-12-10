/**
 * Centralized Intent Classification Service for QuickBite – MunchMate.
 * Classifies every incoming student message into one of 9 explicit intents
 * using the current message and recent conversation history (for follow-ups).
 */

const INTENTS = {
  ORDER_TRACKING: 'ORDER_TRACKING',
  ORDER_HISTORY: 'ORDER_HISTORY',
  FOOD_ORDERING: 'FOOD_ORDERING',
  FOOD_SEARCH: 'FOOD_SEARCH',
  MENU_BROWSING: 'MENU_BROWSING',
  POPULAR_FOOD: 'POPULAR_FOOD',
  FOOD_RECOMMENDATION: 'FOOD_RECOMMENDATION',
  PAYMENT: 'PAYMENT',
  GENERAL_CONVERSATION: 'GENERAL_CONVERSATION',
};

/**
 * Inspects the last assistant turn in conversationHistory to disambiguate
 * short follow-up replies like "I want the second one", "2", or "add it".
 */
function inferFollowUpContext(conversationHistory = []) {
  if (!Array.isArray(conversationHistory) || conversationHistory.length === 0) {
    return null;
  }
  const lastAssistant = [...conversationHistory]
    .reverse()
    .find(m => m && m.role !== 'user' && typeof m.content === 'string' && m.content.trim());

  if (!lastAssistant) return null;
  const text = lastAssistant.content.toLowerCase();

  if (/\b(active orders|which one would you like to track|ord-|qb\d+|token #)\b/i.test(text) &&
      !/\b(added .* to your cart|order summary|how many|available .* options)\b/i.test(text)) {
    return 'ORDER_TRACKING';
  }

  if (/\b(checkout|order summary|confirm|pay now|takeaway|dine-in|packaging|gst)\b/i.test(text)) {
    return 'PAYMENT';
  }

  if (/\b(₹\d+|how many|quantity|available|coffee|maggi|dosa|chai|options|menu|add .* to cart|cart)\b/i.test(text)) {
    return 'FOOD_ORDERING';
  }

  return null;
}

/**
 * Classifies a student's message into one of the 9 MunchMate intents.
 *
 * @param {string} message
 * @param {Array<{role: string, content: string}>} [conversationHistory=[]]
 * @returns {string} One of INTENTS
 */
function classifyIntent(message = '', conversationHistory = []) {
  const q = String(message || '').toLowerCase().trim();
  if (!q) return INTENTS.GENERAL_CONVERSATION;

  // 1. Short follow-up / ordinal selection / bare quantity
  const isOrdinalOrQty =
    /^(the\s+)?(first|1st|second|2nd|third|3rd|fourth|4th|last)\s*(one|item|option|order)?[.!]?$/i.test(q) ||
    /^(i\s+want\s+(the\s+)?(first|1st|second|2nd|third|3rd|last)\s*(one|item|option)?)[.!]?$/i.test(q) ||
    /^\d{1,2}(\s*(please|nos?|plates?|cups?|pieces?))?[.!]?$/i.test(q) ||
    /^(yes|yep|yeah|ok|okay|sure|add it|add that|confirm|place it)[.!]?$/i.test(q);

  if (isOrdinalOrQty) {
    const followUp = inferFollowUpContext(conversationHistory);
    if (followUp) return followUp;
  }

  // 2. Payment / Checkout
  if (/\b(checkout|check out|pay now|proceed to pay|place order|confirm order|payment status|bill|gst|review my order|view cart|my cart|clear cart|remove from cart)\b/i.test(q)) {
    return INTENTS.PAYMENT;
  }

  // 3. Explicit Food Ordering (must be checked BEFORE order tracking so "order me a coffee" never hits tracking)
  if (/\b(can you order|order me|want to order|like to order|order a|order an|order some|order \d+|get me|buy me|add to cart|i'?ll have|i want a|i want an|i want some|give me a|give me \d+)\b/i.test(q)) {
    return INTENTS.FOOD_ORDERING;
  }

  // 4. Explicit Order ID / Tracking
  const hasExplicitOrderId = /\b(QB[0-9]{3,8}|ORD-[0-9]{3,14}(?:-[0-9]{3,6})?)\b/i.test(message);
  if (hasExplicitOrderId ||
      /\b(track|where is my|order status|active orders?|current orders?|my orders?|my latest order|is my order|ready for pickup|token number|pickup status)\b/i.test(q)) {
    return INTENTS.ORDER_TRACKING;
  }

  // 5. Order History
  if (/\b(order history|past order|previous order|recent order|yesterday'?s order|how many orders|what did i order|reorder)\b/i.test(q)) {
    return INTENTS.ORDER_HISTORY;
  }

  // 6. Popular Food
  if (/\b(popular|trending|best\s*seller|most ordered|top rated|hot selling|famous)\b/i.test(q)) {
    return INTENTS.POPULAR_FOOD;
  }

  // 7. Food Recommendations / Budget / Preferences
  if (/\b(recommend|suggest|what should i eat|craving|something tasty|something new|under ₹?\d+|below ₹?\d+|budget|what do i usually eat|favourite|favorite)\b/i.test(q)) {
    return INTENTS.FOOD_RECOMMENDATION;
  }

  // 8. Menu Browsing / Canteens
  if (/\b(menu|available canteens|explore canteens|which canteen|is .* open|canteen open|what'?s on the menu|show all items)\b/i.test(q)) {
    return INTENTS.MENU_BROWSING;
  }

  // 9. Food Search
  if (/\b(do you have|is there|are there|available|price of|how much is|cost of|find food|search)\b/i.test(q)) {
    return INTENTS.FOOD_SEARCH;
  }

  // 10. General Conversation (greetings, support, timings, preferences)
  if (/^(hi|hello|hey|good\s+morning|good\s+afternoon|good\s+evening|gm|namaste|thanks|thank you|bye|help)\b/i.test(q)) {
    return INTENTS.GENERAL_CONVERSATION;
  }

  // Fallback: check if it's a follow-up to an ongoing food or order conversation
  const followUp = inferFollowUpContext(conversationHistory);
  if (followUp) return followUp;

  return INTENTS.GENERAL_CONVERSATION;
}

module.exports = {
  INTENTS,
  classifyIntent,
};
