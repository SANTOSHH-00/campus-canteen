// AI Controller: Handles conversational queries via Gemini LLM with RAG context, streaming SSE, and user feedback
const jwt = require('jsonwebtoken');
const crypto = require('crypto');
const uuidv4 = () => crypto.randomUUID();
const { buildAiContext } = require('../services/aiContextService');
const { generateAiResponse, streamAiResponse } = require('../services/geminiService');
const aiMemoryService = require('../services/aiMemoryService');
const { resolveStudentIdentities, executeManageCart, executeGetCartDetails, executeInitiateCheckout } = require('../services/aiToolsService');
const AiFeedback = require('../models/AiFeedback');

const JWT_SECRET = process.env.JWT_SECRET || 'quickbite-super-secure-jwt-secret-key-2026';

// Extracts and validates student identity from JWT Bearer token with fallback to guest
function extractStudent(req) {
  let studentId = null;
  let studentEmail = '';
  let registrationNumber = '';
  let studentName = '';
  let isAuthenticated = false;

  const authHeader = req.headers['authorization'];
  if (authHeader && authHeader.startsWith('Bearer ')) {
    const token = authHeader.split(' ')[1];
    try {
      const decoded = jwt.verify(token, JWT_SECRET);
      studentId = decoded.uid;
      studentEmail = decoded.email || '';
      registrationNumber = decoded.registrationNumber || '';
      studentName = decoded.name || '';
      isAuthenticated = true;
    } catch (e) {
      isAuthenticated = false;
    }
  }

  if (!isAuthenticated) {
    const headerSid = String(req.headers['x-student-id'] || req.body?.studentId || '').trim();
    const headerReg = String(req.headers['x-student-reg'] || '').trim();
    const headerEmail = String(req.headers['x-student-email'] || '').trim();
    const headerName = String(req.headers['x-student-name'] || req.body?.studentName || '').trim();
    const isGuestId = !headerSid || headerSid === 'guest_student' || headerSid === 'student_guest' || headerSid.toLowerCase().includes('guest');
    if (!isGuestId || headerReg || headerEmail) {
      studentId = (!isGuestId ? headerSid : '') || headerReg || headerEmail;
      studentEmail = headerEmail;
      registrationNumber = headerReg;
      studentName = headerName || 'Student';
      isAuthenticated = true;
    } else {
      studentId = 'guest_student';
      studentName = headerName || 'Student';
    }
  }

  return { studentId, studentEmail, registrationNumber, studentName, isAuthenticated };
}

// Real-Time SSE Stream: Streams AI response tokens alongside contextual recommendations over Server-Sent Events
async function handleChatStream(req, res) {
  const startTime = Date.now();
  try {
    const { message, canteenId, conversationHistory } = req.body;

    if (!message || typeof message !== 'string' || message.trim() === '') {
      return res.status(400).json({ success: false, error: 'Message text is required.' });
    }

    res.setHeader('Content-Type', 'text/event-stream; charset=utf-8');
    res.setHeader('Cache-Control', 'no-cache, no-transform');
    res.setHeader('Connection', 'keep-alive');
    res.setHeader('X-Accel-Buffering', 'no');
    if (res.flushHeaders) res.flushHeaders();

    const { studentId, studentEmail, registrationNumber, studentName, isAuthenticated } = extractStudent(req);

    const authenticatedStudent = { studentId, studentEmail, registrationNumber, studentName, isAuthenticated };
    const requestContext = {
      selectedCanteenId: canteenId || '',
      cartItems: req.body?.cartItems || req.body?.cart || [],
      cartCanteenId: req.body?.cartCanteenId || canteenId || '',
    };

    const contextStartTime = Date.now();
    const {
      intent,
      orderQueryError,
      contextText,
      recommendedItems,
      activeOrders,
      trackedOrder,
      greetingData,
      allCanteens,
      studentMemory,
    } = await buildAiContext({
      studentId,
      studentEmail,
      registrationNumber,
      studentName,
      message: message.trim(),
      selectedCanteenId: canteenId || '',
      conversationHistory: conversationHistory || [],
      isAuthenticated,
    });
    const contextDuration = Date.now() - contextStartTime;
    const messageId = uuidv4();

    const effectiveHistory = (Array.isArray(conversationHistory) && conversationHistory.length > 0)
      ? conversationHistory
      : (studentMemory?.interactionHistory?.recentMessages || []).map(m => ({ role: m.role, content: m.content }));

    let firstTokenTime = null;
    let fullReply = '';
    let metaSent = false;

    const isTrackingIntent = intent === 'ORDER_TRACKING' || intent === 'ORDER_HISTORY';
    const contextActiveOrders = isTrackingIntent ? (activeOrders || []) : [];
    const contextTrackedOrder = isTrackingIntent ? (trackedOrder || null) : null;

    const streamResult = await streamAiResponse({
      userMessage: message.trim(),
      verifiedContext: contextText,
      conversationHistory: effectiveHistory,
      authenticatedStudent,
      requestContext,
      onMeta: (uiData = {}) => {
        metaSent = true;
        const metaPayload = {
          type: 'meta',
          messageId,
          intent,
          recommendedItems: uiData.recommendedItems || recommendedItems || [],
          activeOrders: uiData.activeOrders ?? contextActiveOrders,
          trackedOrder: uiData.trackedOrder ?? contextTrackedOrder,
          cartState: uiData.cartState || null,
          checkoutSummary: uiData.checkoutSummary || null,
          quantityOptions: uiData.quantityOptions || null,
          greetingData: greetingData || null,
          contextDurationMs: contextDuration,
        };
        res.write(`data: ${JSON.stringify(metaPayload)}\n\n`);
      },
      onChunk: (chunk) => {
        if (!firstTokenTime) {
          firstTokenTime = Date.now() - startTime;
        }
        fullReply += chunk;
        res.write(`data: ${JSON.stringify({ type: 'chunk', text: chunk })}\n\n`);
      },
    });

    if (!metaSent) {
      const uiData = streamResult.uiData || {};
      res.write(`data: ${JSON.stringify({
        type: 'meta',
        messageId,
        intent,
        recommendedItems: uiData.recommendedItems || [],
        activeOrders: uiData.activeOrders ?? contextActiveOrders,
        trackedOrder: uiData.trackedOrder ?? contextTrackedOrder,
        cartState: uiData.cartState || null,
        checkoutSummary: uiData.checkoutSummary || null,
        quantityOptions: uiData.quantityOptions || null,
        greetingData: greetingData || null,
        contextDurationMs: contextDuration,
      })}\n\n`);
    }

    const finalReplyText = fullReply || streamResult.reply;
    if (isAuthenticated && !streamResult.serviceUnavailable) {
      await aiMemoryService.updateMemoryAfterTurn({
        authenticatedStudent,
        userMessage: message.trim(),
        assistantReply: finalReplyText,
        toolCallsExecuted: streamResult.toolCallsExecuted || [],
        allCanteens: allCanteens || [],
      });
    }

    const uiData = streamResult.uiData || {};
    const suggestions = generateContextualSuggestions(message, uiData.activeOrders ?? contextActiveOrders, uiData);
    const totalDuration = Date.now() - startTime;

    const donePayload = {
      type: 'done',
      messageId,
      intent,
      serviceUnavailable: Boolean(streamResult.serviceUnavailable || orderQueryError),
      fullReply: finalReplyText,
      modelUsed: streamResult.modelUsed,
      toolCallsExecuted: streamResult.toolCallsExecuted || [],
      suggestions,
      recommendedItems: uiData.recommendedItems || [],
      activeOrders: uiData.activeOrders ?? contextActiveOrders,
      trackedOrder: uiData.trackedOrder ?? contextTrackedOrder,
      cartState: uiData.cartState || null,
      checkoutSummary: uiData.checkoutSummary || null,
      quantityOptions: uiData.quantityOptions || null,
      firstTokenMs: firstTokenTime || totalDuration,
      totalDurationMs: totalDuration,
    };
    res.write(`data: ${JSON.stringify(donePayload)}\n\n`);
    res.end();
  } catch (err) {
    console.error('[AIController] Stream error:', err);
    if (!res.headersSent) {
      return res.status(500).json({ success: false, error: 'Streaming failed.' });
    }
    res.write(`data: ${JSON.stringify({ type: 'error', error: 'Assistant encountered an error while streaming.' })}\n\n`);
    res.end();
  }
}

// Standard REST AI Chat: Generates single JSON response with grounding context and tool invocation
async function handleChat(req, res) {
  const startTime = Date.now();
  try {
    const { message, canteenId, conversationHistory } = req.body;

    if (!message || typeof message !== 'string' || message.trim() === '') {
      return res.status(400).json({
        success: false,
        error: 'Message text is required.',
      });
    }

    const { studentId, studentEmail, registrationNumber, studentName, isAuthenticated } = extractStudent(req);

    const authenticatedStudent = { studentId, studentEmail, registrationNumber, studentName, isAuthenticated };
    const requestContext = {
      selectedCanteenId: canteenId || '',
      cartItems: req.body?.cartItems || req.body?.cart || [],
      cartCanteenId: req.body?.cartCanteenId || canteenId || '',
    };

    const {
      intent,
      orderQueryError,
      contextText,
      recommendedItems,
      activeOrders,
      trackedOrder,
      greetingData,
      allCanteens,
      studentMemory,
    } = await buildAiContext({
      studentId,
      studentEmail,
      registrationNumber,
      studentName,
      message: message.trim(),
      selectedCanteenId: canteenId || '',
      conversationHistory: conversationHistory || [],
      isAuthenticated,
    });

    const effectiveHistory = (Array.isArray(conversationHistory) && conversationHistory.length > 0)
      ? conversationHistory
      : (studentMemory?.interactionHistory?.recentMessages || []).map(m => ({ role: m.role, content: m.content }));

    const { reply, modelUsed, toolCallsExecuted, uiData = {}, serviceUnavailable } = await generateAiResponse({
      userMessage: message.trim(),
      verifiedContext: contextText,
      conversationHistory: effectiveHistory,
      authenticatedStudent,
      requestContext,
    });

    if (isAuthenticated && !serviceUnavailable) {
      await aiMemoryService.updateMemoryAfterTurn({
        authenticatedStudent,
        userMessage: message.trim(),
        assistantReply: reply,
        toolCallsExecuted: toolCallsExecuted || [],
        allCanteens: allCanteens || [],
      });
    }

    const isTrackingIntent = intent === 'ORDER_TRACKING' || intent === 'ORDER_HISTORY';
    const messageId = uuidv4();
    const effectiveActiveOrders = uiData.activeOrders ?? (isTrackingIntent ? activeOrders : []) ?? [];
    const effectiveTrackedOrder = uiData.trackedOrder ?? (isTrackingIntent ? trackedOrder : null) ?? null;
    const effectiveRecommended = uiData.recommendedItems || recommendedItems || [];
    const suggestions = generateContextualSuggestions(message, effectiveActiveOrders, uiData);
    const durationMs = Date.now() - startTime;

    return res.json({
      success: true,
      messageId,
      intent,
      serviceUnavailable: Boolean(serviceUnavailable || orderQueryError),
      reply,
      modelUsed,
      toolCallsExecuted: toolCallsExecuted || [],
      suggestions,
      recommendedItems: effectiveRecommended,
      hasActiveOrders: effectiveActiveOrders.length > 0,
      trackedOrder: effectiveTrackedOrder,
      activeOrders: effectiveActiveOrders,
      cartState: uiData.cartState || null,
      checkoutSummary: uiData.checkoutSummary || null,
      quantityOptions: uiData.quantityOptions || null,
      greetingData: greetingData || null,
      durationMs,
    });
  } catch (err) {
    console.error('[AIController] Error processing chat request:', err);
    return res.status(500).json({
      success: false,
      error: 'MunchMate is temporarily unavailable. Please try again shortly.',
      details: process.env.NODE_ENV !== 'production' ? err.message : undefined,
    });
  }
}

// Feedback Recording: Records student thumbs-up/down ratings and comments for response evaluation
async function handleFeedback(req, res) {
  try {
    const { messageId, userQuestion, assistantResponse, feedbackType, reason } = req.body;

    if (!messageId || typeof messageId !== 'string') {
      return res.status(400).json({
        success: false,
        error: 'messageId is required to associate feedback.',
      });
    }

    if (!feedbackType || !['positive', 'negative'].includes(feedbackType.toLowerCase())) {
      return res.status(400).json({
        success: false,
        error: 'feedbackType must be either "positive" or "negative".',
      });
    }

    const { studentId, studentEmail } = extractStudent(req);
    const typeNormalized = feedbackType.toLowerCase();

    const feedbackDoc = await AiFeedback.findOneAndUpdate(
      { studentId, messageId },
      {
        $set: {
          feedbackId: uuidv4(),
          studentId,
          studentEmail,
          messageId,
          userQuestion: userQuestion ? String(userQuestion).slice(0, 1000) : '',
          assistantResponse: assistantResponse ? String(assistantResponse).slice(0, 2000) : '',
          feedbackType: typeNormalized,
          reason: reason ? String(reason).slice(0, 500) : '',
        },
      },
      { upsert: true, new: true, setDefaultsOnInsert: true }
    );

    console.info(`[AIController] Feedback recorded: student=${studentId}, message=${messageId}, type=${typeNormalized}`);

    return res.json({
      success: true,
      message: 'Feedback recorded successfully. Thank you for helping MunchMate improve!',
      feedback: {
        id: feedbackDoc.feedbackId,
        messageId: feedbackDoc.messageId,
        feedbackType: feedbackDoc.feedbackType,
        updatedAt: feedbackDoc.updatedAt,
      },
    });
  } catch (err) {
    console.error('[AIController] Error recording feedback:', err);
    return res.status(500).json({
      success: false,
      error: 'Failed to record feedback.',
      details: process.env.NODE_ENV !== 'production' ? err.message : undefined,
    });
  }
}

// Analytics: Computes satisfaction percentage and review summaries
async function handleFeedbackAnalytics(req, res) {
  try {
    const total = await AiFeedback.countDocuments();
    const positive = await AiFeedback.countDocuments({ feedbackType: 'positive' });
    const negative = await AiFeedback.countDocuments({ feedbackType: 'negative' });

    const recentNegative = await AiFeedback.find({ feedbackType: 'negative' })
      .sort({ createdAt: -1 })
      .limit(20)
      .select('userQuestion assistantResponse reason createdAt');

    const satisfactionRate = total > 0 ? ((positive / total) * 100).toFixed(1) : '100.0';

    return res.json({
      success: true,
      analytics: {
        totalFeedbackCount: total,
        positiveCount: positive,
        negativeCount: negative,
        satisfactionRatePercent: Number(satisfactionRate),
        recentNegativeFeedback: recentNegative,
      },
    });
  } catch (err) {
    console.error('[AIController] Error retrieving feedback analytics:', err);
    return res.status(500).json({
      success: false,
      error: 'Failed to retrieve feedback analytics.',
    });
  }
}

// Generates contextual follow-up quick suggestion chips based on query intent & UI state
function generateContextualSuggestions(userMessage, activeOrders, uiData = {}) {
  if (uiData.checkoutSummary) {
    return [
      "Edit Order",
      "Add more items",
    ];
  }
  if (uiData.cartState && !uiData.cartState.isEmpty && uiData.cartState.itemCount > 0) {
    return [
      "Continue to Checkout",
      "View cart",
      "Add more items",
    ];
  }
  const query = (userMessage || '').toLowerCase();

  if (query.includes('track') || query.includes('status') || query.includes('where is my')) {
    if (!activeOrders || activeOrders.length === 0) {
      return [
        "View order history",
        "What's popular today?",
        "Suggest something under ₹50",
      ];
    }
    return [
      "What's popular today?",
      "Suggest something under ₹50",
      "Explore available canteens",
    ];
  }

  if (query.includes('recommend') || query.includes('eat') || query.includes('popular') || query.includes('price')) {
    return [
      "Suggest something new",
      "Suggest something under ₹50",
      "Track my orders",
    ];
  }

  return [
    "What's popular today?",
    "Suggest something under ₹50",
    "Track my orders",
    "What do I usually eat?",
  ];
}

function getInitialSuggestions(req, res) {
  return res.json({
    success: true,
    suggestions: [
      "Recommend something tasty",
      "What's popular today?",
      "Find food under ₹100",
      "Track my latest order",
      "Check my order status",
      "Explore available canteens",
    ],
  });
}

// GET /api/ai/memory - Retrieve authenticated student's long-term memory & recent conversation
async function handleGetMemory(req, res) {
  try {
    const authStudent = extractStudent(req);
    if (!authStudent.isAuthenticated) {
      return res.status(401).json({ success: false, error: 'Authentication required to access AI memory.' });
    }
    const [memory, identities] = await Promise.all([
      aiMemoryService.getStudentMemory(authStudent),
      resolveStudentIdentities(authStudent),
    ]);
    const Canteen = require('../models/Canteen');
    const allCanteens = await Canteen.find({}).lean().catch(() => []);
    const orderingContext = await aiMemoryService.computeOrderingContext(identities, allCanteens);

    return res.json({
      success: true,
      preferences: memory?.preferences || {},
      interactionHistory: {
        discussedItems: memory?.interactionHistory?.discussedItems || [],
        conversationSummary: memory?.interactionHistory?.conversationSummary || '',
        recentMessages: (memory?.interactionHistory?.recentMessages || []).slice(-16),
      },
      orderingContext,
    });
  } catch (err) {
    console.error('[AIController] Error getting memory:', err);
    return res.status(500).json({ success: false, error: 'Failed to retrieve AI memory.' });
  }
}

// PUT /api/ai/memory/preferences - Update or manage remembered preferences
async function handleUpdatePreferences(req, res) {
  try {
    const authStudent = extractStudent(req);
    if (!authStudent.isAuthenticated) {
      return res.status(401).json({ success: false, error: 'Authentication required.' });
    }
    const updated = await aiMemoryService.updateUserPreferences(authStudent, req.body || {});
    return res.json({
      success: true,
      preferences: updated?.preferences || {},
    });
  } catch (err) {
    console.error('[AIController] Error updating preferences:', err);
    return res.status(500).json({ success: false, error: 'Failed to update preferences.' });
  }
}

// DELETE /api/ai/memory - Clear conversational memory, preferences, or all memory
async function handleClearMemory(req, res) {
  try {
    const authStudent = extractStudent(req);
    if (!authStudent.isAuthenticated) {
      return res.status(401).json({ success: false, error: 'Authentication required.' });
    }
    const scope = String(req.query.scope || req.body?.scope || 'conversation').toLowerCase();
    const validScope = ['conversation', 'preferences', 'all'].includes(scope) ? scope : 'conversation';
    await aiMemoryService.clearStudentMemory(authStudent, validScope);
    return res.json({
      success: true,
      scope: validScope,
      message: validScope === 'preferences'
        ? 'Remembered food preferences cleared.'
        : validScope === 'all'
          ? 'All MunchMate memory cleared.'
          : 'Conversational memory cleared.',
    });
  } catch (err) {
    console.error('[AIController] Error clearing memory:', err);
    return res.status(500).json({ success: false, error: 'Failed to clear memory.' });
  }
}

// POST /api/ai/cart/action - Direct interactive cart/checkout action from in-chat UI cards
async function handleCartAction(req, res) {
  try {
    const authStudent = extractStudent(req);
    if (!authStudent.isAuthenticated) {
      return res.status(401).json({ success: false, error: 'Authentication required.' });
    }
    const { action, dishNameOrId, quantity, canteenId, fulfillmentType, cartItems, cartCanteenId } = req.body || {};
    const requestContext = {
      selectedCanteenId: canteenId || '',
      cartItems: cartItems || [],
      cartCanteenId: cartCanteenId || canteenId || '',
    };

    if (action === 'checkout') {
      const checkoutRes = await executeInitiateCheckout({ fulfillmentType: fulfillmentType || 'TAKEAWAY' }, authStudent, requestContext);
      return res.status(checkoutRes.success ? 200 : 400).json(checkoutRes);
    }

    if (action === 'get') {
      const cartRes = await executeGetCartDetails({ fulfillmentType: fulfillmentType || 'TAKEAWAY' }, authStudent, requestContext);
      return res.json(cartRes);
    }

    const cartRes = await executeManageCart(
      { action, dishNameOrId, quantity, canteenId },
      authStudent,
      requestContext
    );
    return res.status(cartRes.success ? 200 : 400).json(cartRes);
  } catch (err) {
    console.error('[AIController] Cart action error:', err);
    return res.status(500).json({ success: false, error: 'Failed to update cart.' });
  }
}

module.exports = {
  handleChat,
  handleChatStream,
  handleFeedback,
  handleFeedbackAnalytics,
  getInitialSuggestions,
  handleGetMemory,
  handleUpdatePreferences,
  handleClearMemory,
  handleCartAction,
};
