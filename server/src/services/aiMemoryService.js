/**
 * AI Memory Service for QuickBite – MunchMate
 * Manages short-term conversational continuity and long-term user-specific memory
 * strictly isolated per authenticated student.
 *
 * Privacy & Safety:
 * - Never stores passwords, OTPs, payment credentials, or sensitive tokens.
 * - Strictly keyed by resolved student identity.
 */

const mongoose = require('mongoose');
const AiMemory = require('../models/AiMemory');
const Order = require('../models/Order');
const Canteen = require('../models/Canteen');
const User = require('../models/User');

const SENSITIVE_PATTERN = /\b(password|passwd|otp|pin|cvv|card\s*number|upi\s*pin|secret|token|bearer)\b/i;

function isSafeToRemember(text) {
  if (!text || typeof text !== 'string') return false;
  if (SENSITIVE_PATTERN.test(text)) return false;
  if (/\b\d{12,19}\b/.test(text)) return false; // Potential card/account numbers
  return true;
}

function sanitizeNote(text) {
  return String(text || '').replace(/\s+/g, ' ').trim().slice(0, 140);
}

/**
 * Resolves canonical student key and all associated identities from authenticatedStudent.
 */
async function resolveMemoryKey(authenticatedStudent) {
  if (
    !authenticatedStudent ||
    !authenticatedStudent.isAuthenticated ||
    !authenticatedStudent.studentId ||
    authenticatedStudent.studentId === 'guest_student'
  ) {
    return null;
  }

  const identities = new Set();
  if (authenticatedStudent.studentId) identities.add(String(authenticatedStudent.studentId).trim());
  if (authenticatedStudent.studentEmail) {
    identities.add(String(authenticatedStudent.studentEmail).toLowerCase().trim());
  }
  if (authenticatedStudent.registrationNumber) {
    identities.add(String(authenticatedStudent.registrationNumber).trim());
  }

  let canonicalId = String(authenticatedStudent.studentId).trim();

  try {
    const orConds = [];
    if (authenticatedStudent.studentId) orConds.push({ uid: authenticatedStudent.studentId });
    if (authenticatedStudent.studentEmail) {
      orConds.push({ email: authenticatedStudent.studentEmail.toLowerCase().trim() });
    }
    if (authenticatedStudent.registrationNumber) {
      orConds.push({ registrationNumber: authenticatedStudent.registrationNumber.trim() });
    }

    if (orConds.length > 0) {
      const userDoc = await User.findOne({ $or: orConds }).lean();
      if (userDoc) {
        if (userDoc.uid) {
          canonicalId = String(userDoc.uid).trim();
          identities.add(canonicalId);
        }
        if (userDoc.email) identities.add(String(userDoc.email).toLowerCase().trim());
        if (userDoc.registrationNumber) identities.add(String(userDoc.registrationNumber).trim());
      }
    }
  } catch (err) {
    // Continue with JWT identities if DB lookup fails
  }

  const uniqueIds = Array.from(identities).filter(Boolean);
  return { canonicalId, identities: uniqueIds };
}

/**
 * Retrieves the student's AiMemory document (creating an empty one in memory if none exists yet).
 */
async function getStudentMemory(authenticatedStudent) {
  const keyInfo = await resolveMemoryKey(authenticatedStudent);
  if (!keyInfo) return null;

  try {
    // Avoid 10s Mongoose buffering in offline unit tests unless AiMemory.findOne is mocked
    if (mongoose.connection.readyState !== 1 && AiMemory.findOne === mongoose.Model.findOne) {
      return null;
    }
    const doc = await AiMemory.findOne({
      $or: [
        { studentId: keyInfo.canonicalId },
        { studentIdentities: { $in: keyInfo.identities } },
      ],
    }).lean();

    if (doc) return doc;

    return {
      studentId: keyInfo.canonicalId,
      studentIdentities: keyInfo.identities,
      preferences: {
        dietary: 'unknown',
        spiceLevel: 'unknown',
        dislikedItems: [],
        likedCategories: [],
        explicitNotes: [],
        preferredCanteenId: '',
        preferredCanteenName: '',
      },
      interactionHistory: {
        discussedItems: [],
        frequentTopics: [],
        selectedRecommendations: [],
        conversationSummary: '',
        recentMessages: [],
      },
    };
  } catch (err) {
    console.warn('[AiMemoryService] Failed to load student memory:', err.message);
    return null;
  }
}

/**
 * Computes real-time ordering context from the student's actual MongoDB Order records.
 */
async function computeOrderingContext(identities, allCanteens = []) {
  if (!Array.isArray(identities) || identities.length === 0) {
    return {
      totalOrdersPlaced: 0,
      frequentlyOrderedItems: [],
      preferredCanteen: null,
      lastOrderSummary: null,
    };
  }

  try {
    const isCountMocked = Order.countDocuments !== mongoose.Model.countDocuments;
    const [counted, recentOrders] = await Promise.all([
      (mongoose.connection.readyState === 1 || isCountMocked)
        ? Order.countDocuments({ studentId: { $in: identities } }).catch(() => null)
        : Promise.resolve(null),
      Order.find({ studentId: { $in: identities } })
        .sort({ createdAt: -1, orderPlacedAt: -1 })
        .limit(25)
        .lean(),
    ]);
    const totalOrdersPlaced = typeof counted === 'number' ? counted : (recentOrders ? recentOrders.length : 0);

    if (!recentOrders || recentOrders.length === 0) {
      return {
        totalOrdersPlaced: totalOrdersPlaced || 0,
        frequentlyOrderedItems: [],
        preferredCanteen: null,
        lastOrderSummary: null,
      };
    }

    const canteenNameMap = new Map((allCanteens || []).map(c => [c.id, c.name]));
    const itemCounts = new Map();
    const canteenCounts = new Map();

    for (const order of recentOrders) {
      const cId = order.canteenId || '';
      const cName = order.pickupCanteenName || canteenNameMap.get(cId) || cId || 'Campus Canteen';
      if (cId) {
        const prev = canteenCounts.get(cId) || { canteenId: cId, canteenName: cName, count: 0 };
        prev.count += 1;
        canteenCounts.set(cId, prev);
      }

      for (const item of order.items || []) {
        if (!item || !item.name) continue;
        const key = item.name.trim().toLowerCase();
        const prev = itemCounts.get(key) || { name: item.name.trim(), count: 0 };
        prev.count += Number(item.quantity) || 1;
        itemCounts.set(key, prev);
      }
    }

    const frequentlyOrderedItems = Array.from(itemCounts.values())
      .sort((a, b) => b.count - a.count)
      .slice(0, 5);

    const sortedCanteens = Array.from(canteenCounts.values()).sort((a, b) => b.count - a.count);
    const preferredCanteen = sortedCanteens.length > 0 ? sortedCanteens[0] : null;

    const latest = recentOrders[0];
    const lastOrderSummary = latest
      ? {
          orderId: latest.orderId,
          canteenName: latest.pickupCanteenName || canteenNameMap.get(latest.canteenId) || latest.canteenId,
          status: latest.status,
          totalAmount: latest.totalAmount,
          items: (latest.items || []).map(i => `${i.name} x${i.quantity || 1}`).join(', '),
          placedAt: latest.orderPlacedAtLocal || latest.orderDate || (latest.createdAt ? new Date(latest.createdAt).toLocaleDateString('en-IN') : ''),
        }
      : null;

    return {
      totalOrdersPlaced,
      frequentlyOrderedItems,
      preferredCanteen,
      lastOrderSummary,
    };
  } catch (err) {
    console.warn('[AiMemoryService] Failed to compute ordering context:', err.message);
    return {
      totalOrdersPlaced: 0,
      frequentlyOrderedItems: [],
      preferredCanteen: null,
      lastOrderSummary: null,
    };
  }
}

/**
 * Extracts explicit user preferences from a message and persists both preferences
 * and short-term conversation messages + rolling summary.
 */
async function updateMemoryAfterTurn({
  authenticatedStudent,
  userMessage,
  assistantReply,
  toolCallsExecuted = [],
  allCanteens = [],
}) {
  const keyInfo = await resolveMemoryKey(authenticatedStudent);
  if (!keyInfo) return null;

  const cleanUserMsg = String(userMessage || '').trim();
  const cleanReply = String(assistantReply || '').trim();
  if (!cleanUserMsg) return null;

  try {
    let mem = await AiMemory.findOne({
      $or: [
        { studentId: keyInfo.canonicalId },
        { studentIdentities: { $in: keyInfo.identities } },
      ],
    });

    if (!mem) {
      mem = new AiMemory({
        studentId: keyInfo.canonicalId,
        studentIdentities: keyInfo.identities,
      });
    } else {
      const mergedIds = new Set([...(mem.studentIdentities || []), ...keyInfo.identities]);
      mem.studentIdentities = Array.from(mergedIds);
    }

    const lower = cleanUserMsg.toLowerCase();

    // 1. Detect dietary preferences
    if (/\b(i am|i'm|im|prefer|only eat|strictly)\s+(pure\s+)?veg(etarian)?\b/i.test(lower) || /\bveg only\b/i.test(lower)) {
      mem.preferences.dietary = 'veg';
      addUniqueNote(mem.preferences.explicitNotes, 'Prefers vegetarian food', 15);
    } else if (/\b(i am|i'm|im|prefer)\s+non[\s-]?veg(etarian)?\b/i.test(lower)) {
      mem.preferences.dietary = 'non-veg';
      addUniqueNote(mem.preferences.explicitNotes, 'Eats non-vegetarian food', 15);
    } else if (/\beggetarian\b/i.test(lower)) {
      mem.preferences.dietary = 'eggetarian';
      addUniqueNote(mem.preferences.explicitNotes, 'Eggetarian preference', 15);
    }

    // 2. Detect spice level preferences
    if (/\b(don'?t|do not|dont|no|hate|avoid|dislike)\s+(like\s+)?(spicy|hot|chilli|chili)\b/i.test(lower) || /\bnot\s+spicy\b/i.test(lower)) {
      mem.preferences.spiceLevel = 'no-spicy';
      addUniqueNote(mem.preferences.explicitNotes, 'Dislikes spicy food', 15);
      addUniqueNote(mem.preferences.dislikedItems, 'spicy food', 15);
    } else if (/\b(mild|less spicy|low spice)\b/i.test(lower)) {
      mem.preferences.spiceLevel = 'mild';
      addUniqueNote(mem.preferences.explicitNotes, 'Prefers mild spice level', 15);
    } else if (/\b(love|like|prefer|want)\s+(extra\s+)?spicy\b/i.test(lower)) {
      mem.preferences.spiceLevel = 'spicy';
      addUniqueNote(mem.preferences.explicitNotes, 'Likes spicy food', 15);
    }

    // 3. Detect explicit dislikes ("I don't like X", "I hate X", "allergic to X")
    const dislikeMatch = cleanUserMsg.match(/\b(?:i\s+(?:don'?t|do\s+not|dont)\s+like|i\s+hate|i\s+dislike|allergic\s+to|avoid)\s+([a-z0-9\s]{2,35})(?:[.!?,]|$)/i);
    if (dislikeMatch && dislikeMatch[1]) {
      const target = sanitizeNote(dislikeMatch[1]);
      if (target && isSafeToRemember(target) && !/^(it|that|this|them|order)$/i.test(target)) {
        addUniqueNote(mem.preferences.dislikedItems, target.toLowerCase(), 15);
        addUniqueNote(mem.preferences.explicitNotes, `Avoids ${target}`, 15);
      }
    }

    // 4. Detect explicit likes ("I love X", "I like X", "my favorite is X")
    const likeMatch = cleanUserMsg.match(/\b(?:i\s+(?:really\s+)?(?:love|like|enjoy|prefer)|my\s+favou?rite\s+(?:is|food\s+is))\s+([a-z0-9\s]{2,35})(?:[.!?,]|$)/i);
    if (likeMatch && likeMatch[1]) {
      const target = sanitizeNote(likeMatch[1]);
      if (target && isSafeToRemember(target) && !/^(it|that|this|them|order|food)$/i.test(target)) {
        addUniqueNote(mem.preferences.explicitNotes, `Likes ${target}`, 15);
      }
    }

    // 5. Track discussed items from tool calls
    for (const tc of toolCallsExecuted || []) {
      if (tc?.args?.dishName) {
        addUniqueNote(mem.interactionHistory.discussedItems, sanitizeNote(tc.args.dishName), 10);
      }
      if (tc?.args?.dishNameOrId) {
        addUniqueNote(mem.interactionHistory.discussedItems, sanitizeNote(tc.args.dishNameOrId), 10);
      }
      if (tc?.args?.canteenId && Array.isArray(allCanteens)) {
        const matched = allCanteens.find(c => c.id === tc.args.canteenId);
        if (matched && !mem.preferences.preferredCanteenId) {
          mem.preferences.preferredCanteenId = matched.id;
          mem.preferences.preferredCanteenName = matched.name;
        }
      }
    }

    // 6. Store recent messages (only safe text)
    if (isSafeToRemember(cleanUserMsg)) {
      mem.interactionHistory.recentMessages.push({
        role: 'user',
        content: cleanUserMsg.slice(0, 600),
        timestamp: new Date(),
      });
    }
    if (cleanReply && isSafeToRemember(cleanReply)) {
      mem.interactionHistory.recentMessages.push({
        role: 'model',
        content: cleanReply.slice(0, 900),
        timestamp: new Date(),
      });
    }

    // Keep last 16 messages in DB; summarize older ones concisely
    if (mem.interactionHistory.recentMessages.length > 16) {
      const overflow = mem.interactionHistory.recentMessages.slice(
        0,
        mem.interactionHistory.recentMessages.length - 16
      );
      mem.interactionHistory.recentMessages = mem.interactionHistory.recentMessages.slice(-16);

      const userSnippets = overflow
        .filter(m => m.role === 'user')
        .map(m => m.content.slice(0, 80))
        .join('; ');
      if (userSnippets) {
        const prevSum = mem.interactionHistory.conversationSummary || '';
        const combined = prevSum ? `${prevSum} | ${userSnippets}` : userSnippets;
        mem.interactionHistory.conversationSummary = combined.slice(-900);
      }
    }

    mem.lastInteractionAt = new Date();
    await mem.save();
    return mem.toObject();
  } catch (err) {
    console.warn('[AiMemoryService] Failed to persist memory:', err.message);
    return null;
  }
}

function addUniqueNote(arr, value, maxLen = 15) {
  if (!value) return;
  const normalized = value.trim().toLowerCase();
  const exists = arr.some(item => String(item).trim().toLowerCase() === normalized);
  if (!exists) {
    arr.push(value.trim());
    if (arr.length > maxLen) {
      arr.splice(0, arr.length - maxLen);
    }
  }
}

/**
 * Updates explicit user preferences (e.g., from tool call or settings UI).
 */
async function updateUserPreferences(authenticatedStudent, updates = {}) {
  const keyInfo = await resolveMemoryKey(authenticatedStudent);
  if (!keyInfo) return null;

  try {
    let mem = await AiMemory.findOne({
      $or: [
        { studentId: keyInfo.canonicalId },
        { studentIdentities: { $in: keyInfo.identities } },
      ],
    });

    if (!mem) {
      mem = new AiMemory({
        studentId: keyInfo.canonicalId,
        studentIdentities: keyInfo.identities,
      });
    }

    if (updates.dietary && ['veg', 'non-veg', 'eggetarian', 'unknown'].includes(updates.dietary)) {
      mem.preferences.dietary = updates.dietary;
    }
    if (updates.spiceLevel && ['no-spicy', 'mild', 'medium', 'spicy', 'unknown'].includes(updates.spiceLevel)) {
      mem.preferences.spiceLevel = updates.spiceLevel;
    }
    if (typeof updates.preferredCanteenId === 'string') {
      mem.preferences.preferredCanteenId = updates.preferredCanteenId.trim();
      if (updates.preferredCanteenName) {
        mem.preferences.preferredCanteenName = updates.preferredCanteenName.trim();
      } else if (updates.preferredCanteenId) {
        const canteen = await Canteen.findOne({ id: updates.preferredCanteenId.trim() }).lean();
        if (canteen) mem.preferences.preferredCanteenName = canteen.name;
      } else {
        mem.preferences.preferredCanteenName = '';
      }
    }
    if (Array.isArray(updates.dislikedItems)) {
      mem.preferences.dislikedItems = updates.dislikedItems
        .map(sanitizeNote)
        .filter(s => s && isSafeToRemember(s))
        .slice(0, 15);
    }
    if (Array.isArray(updates.explicitNotes)) {
      mem.preferences.explicitNotes = updates.explicitNotes
        .map(sanitizeNote)
        .filter(s => s && isSafeToRemember(s))
        .slice(0, 15);
    }
    if (updates.addNote && isSafeToRemember(updates.addNote)) {
      addUniqueNote(mem.preferences.explicitNotes, sanitizeNote(updates.addNote), 15);
    }
    if (updates.removeNote) {
      const target = String(updates.removeNote).trim().toLowerCase();
      mem.preferences.explicitNotes = (mem.preferences.explicitNotes || []).filter(
        n => n.trim().toLowerCase() !== target
      );
      mem.preferences.dislikedItems = (mem.preferences.dislikedItems || []).filter(
        n => n.trim().toLowerCase() !== target
      );
    }

    mem.lastInteractionAt = new Date();
    await mem.save();
    return mem.toObject();
  } catch (err) {
    console.warn('[AiMemoryService] Failed to update preferences:', err.message);
    return null;
  }
}

/**
 * Clears conversational memory, preferences, or all AI memory for the authenticated student.
 */
async function clearStudentMemory(authenticatedStudent, scope = 'conversation') {
  const keyInfo = await resolveMemoryKey(authenticatedStudent);
  if (!keyInfo) return false;

  try {
    const query = {
      $or: [
        { studentId: keyInfo.canonicalId },
        { studentIdentities: { $in: keyInfo.identities } },
      ],
    };

    if (scope === 'all') {
      await AiMemory.deleteMany(query);
      return true;
    }

    if (scope === 'preferences') {
      await AiMemory.updateMany(query, {
        $set: {
          'preferences.dietary': 'unknown',
          'preferences.spiceLevel': 'unknown',
          'preferences.dislikedItems': [],
          'preferences.likedCategories': [],
          'preferences.explicitNotes': [],
          'preferences.preferredCanteenId': '',
          'preferences.preferredCanteenName': '',
        },
      });
      return true;
    }

    // Default: 'conversation' (short-term conversational memory + summary)
    await AiMemory.updateMany(query, {
      $set: {
        'interactionHistory.recentMessages': [],
        'interactionHistory.conversationSummary': '',
      },
    });
    return true;
  } catch (err) {
    console.warn('[AiMemoryService] Failed to clear memory:', err.message);
    return false;
  }
}

module.exports = {
  resolveMemoryKey,
  getStudentMemory,
  computeOrderingContext,
  updateMemoryAfterTurn,
  updateUserPreferences,
  clearStudentMemory,
  isSafeToRemember,
};
