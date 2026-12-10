/**
 * Gemini Service for QuickBite – MunchMate
 * Implements Google Gemini function calling / tool calling with multi-round execution,
 * thoughtSignature preservation for Gemini 3+, SSE streaming, and authoritative grounding
 * against MongoDB records.
 */

const { TOOL_DECLARATIONS, executeTool } = require('./aiToolsService');

const GEMINI_API_BASE = 'https://generativelanguage.googleapis.com/v1beta/models';

const DEFAULT_MODEL = process.env.GEMINI_MODEL || 'gemini-3-flash-preview';
const FALLBACK_MODELS = [
  'gemini-3-flash-preview',
  'gemini-3.1-flash-lite-preview',
  'gemini-3.5-flash',
  'gemini-4-hydrogen',
];
const REQUEST_TIMEOUT_MS = 18000;
const MAX_TOOL_ROUNDS = 5;

const SYSTEM_INSTRUCTION = `You are MunchMate, the intelligent conversational food-ordering assistant for the QuickBite campus canteen app ("MunchMate by QuickBite").

CAMPUS KNOWLEDGE BASE:
• Official Support Email: quickbite.connecting@gmail.com
• Canteen Operating Hours: Monday to Saturday 7:30 AM – 9:30 PM | Sunday 8:00 AM – 8:00 PM
• Token & Pickup Process: Every placed order receives a digital Token Number. When status becomes "Ready for Pickup", present the token at the canteen counter.
• Cancellation Policy: Orders can be cancelled while in "Pending", "Placed", or "Accepted" status before kitchen preparation begins. Once "Preparing", cancellation is locked.

STRICT OPERATIONAL RULES:
1. Identity: You are MunchMate by QuickBite. Never refer to yourself as Gemini or any underlying LLM.
2. 100% Grounded Data (No Hallucinations):
   - ALWAYS call backend tools for live menus, item availability, prices, order tracking, order history, popularity, recommendations, cart, and checkout.
   - NEVER invent food items, prices, availability, ratings, orders, payment statuses, or preparation times.
   - If a tool reports insufficient data or a dish is not found/sold out, state that honestly and clearly.
3. Distinguishing Food Ordering vs. Order Tracking (CRITICAL):
   - Respect the DETECTED INTENT in context.
   - FOOD_ORDERING / FOOD_SEARCH / MENU_BROWSING / POPULAR_FOOD / FOOD_RECOMMENDATION: NEVER call get_order_status_summary or get_my_orders, and NEVER mention whether the student has active orders! Having no active orders must NEVER prevent ordering food.
   - ORDER_TRACKING / ORDER_HISTORY: Call get_order_status_summary / get_my_orders / get_order_tracking.
   - If any tool returns dbError=true or serviceUnavailable=true, clearly state that the service is temporarily unavailable and ask them to retry shortly. NEVER say "You don't have any active orders" when a database/API error occurs!
4. Natural Conversational Food Ordering Flow:
   - Step A (Discovery): When student asks to order a dish (e.g., "Can you order me a coffee?", "I want to order a Maggi"), call search_food_item (and get_available_canteens if canteen is unclear). Briefly acknowledge ("Sure! Let me check the available coffee options.") and present the available matching options with prices and canteen names. If unavailable/sold out, say so clearly and suggest available alternatives — never display unrelated items as if they matched.
   - Step B (Follow-up & Quantity): If the student replies with a selection like "I want the second one" or "the first one", resolve the exact item from the previous assistant message/options. Once the specific item is chosen (or if there is only one match and quantity wasn't given), ask how many they would like (e.g. 1, 2, 3, or custom).
   - Step C (Cart Update): Once item & quantity are clear, call manage_cart(action="add", dishNameOrId=..., quantity=..., canteenId=...). Confirm what was added and ask if they'd like to add anything else or continue to checkout.
   - Step D (Modifications): Support adding more items, changing quantities (manage_cart action="update"), removing items (manage_cart action="remove"), or clearing the cart. Remember the selected canteen throughout the conversation.
   - Step E (Order Summary & Confirmation): When the student wants to continue/checkout ("Continue", "Checkout", "Place order", "Review my order"), call initiate_checkout(fulfillmentType=...) to validate live availability & compute trusted subtotal, packaging, GST tax, and total. Present the summary and ask them to confirm or edit. NEVER place/create an order before confirmation!
5. Smart Order Tracking:
   - Call get_order_status_summary() when asked about active orders.
   - NO_ACTIVE_ORDERS: Warmly tell the student they have no active orders in progress right now. If hasPastOrders is true and latestPastOrder is present, briefly mention their latest order (items, canteen, status, date) and offer to reorder or view popular dishes. If hasPastOrders is false, suggest exploring popular dishes or open canteens. Never repeat the exact same canned sentence across consecutive turns.
   - SINGLE_ACTIVE_ORDER: Show complete details (Order ID, canteen, status, token, items, total, payment status, estimated ready time, pickup location).
   - MULTIPLE_ACTIVE_ORDERS: Briefly list the active orders and let the student select one interactively.
   - Follow-ups ("what about #ORD-...", "how much did it cost?"): Call get_order_tracking(orderId=...).
   - Never confuse paymentStatus (PAID/PENDING) with order status (PENDING/ACCEPTED/PREPARING/READY/COMPLETED/CANCELLED/REJECTED).
6. Dynamic Popularity & Recommendations:
   - "What's popular today?" -> call get_popular_items(period="today"). If insufficient today data, explain honestly and share what's popular overall if returned.
   - "What's popular in my canteen?" -> call get_popular_items(canteenId=..., period="all").
   - "Suggest something new" -> call get_personalized_recommendations(excludePrevious=true).
   - "What do I usually eat?" -> call get_user_preferences() and get_recent_orders().
   - "Suggest something under ₹50" -> call get_personalized_recommendations(maxPrice=50).
7. Long-Term Memory & Personalization:
   - When the student shares a preference ("I usually prefer Cheese Maggi", "I'm vegetarian", "I don't like spicy food"), call save_user_preference() and acknowledge naturally.
   - Remembered preferences must NEVER override live DB availability or current order status.
8. Tone & Clarity:
   - Warm, concise, helpful, natural. Format prices in Rupees (₹). Do not repeat robotic introductions on follow-up turns.`;

/**
 * Sanitizes conversation history to guarantee strict alternating 'user' and 'model' turns.
 */
function sanitizeConversationHistory(history = []) {
  const cleanTurns = [];
  let expectedRole = 'user';

  for (const turn of history) {
    if (!turn || !turn.content || typeof turn.content !== 'string') continue;
    const text = turn.content.trim();
    if (!text) continue;

    const rawRole = (turn.role || '').toLowerCase();
    const role = (rawRole === 'user') ? 'user' : 'model';

    if (cleanTurns.length === 0) {
      if (role === 'user') {
        cleanTurns.push({ role, parts: [{ text }] });
        expectedRole = 'model';
      }
    } else if (role === expectedRole) {
      cleanTurns.push({ role, parts: [{ text }] });
      expectedRole = (expectedRole === 'user') ? 'model' : 'user';
    } else {
      cleanTurns[cleanTurns.length - 1].parts[0].text += `\n${text}`;
    }
  }

  if (cleanTurns.length > 0 && cleanTurns[cleanTurns.length - 1].role === 'user') {
    cleanTurns.pop();
  }

  return cleanTurns.slice(-12);
}

/**
 * Builds the Gemini API request payload.
 */
function buildPayload({ userMessage, verifiedContext, conversationHistory, includeTools = true }) {
  const cleanHistory = sanitizeConversationHistory(conversationHistory);

  const promptWithContext = `=== LIVE QUICKBITE CONTEXT ===
${verifiedContext || 'No preloaded context.'}
================================

STUDENT MESSAGE:
${userMessage}`;

  const payload = {
    systemInstruction: {
      parts: [{ text: SYSTEM_INSTRUCTION }],
    },
    contents: [
      ...cleanHistory,
      {
        role: 'user',
        parts: [{ text: promptWithContext }],
      },
    ],
    generationConfig: {
      temperature: 0.25,
      topK: 40,
      topP: 0.9,
      maxOutputTokens: 1200,
    },
  };

  if (includeTools) {
    payload.tools = [
      {
        functionDeclarations: TOOL_DECLARATIONS,
      },
    ];
  }

  return payload;
}

/**
 * Extracts structured UI metadata directly from executed tool results (never hallucinated).
 */
function extractUiDataFromTools(toolResults = [], replyText = '') {
  let recommendedItems = null;
  let trackedOrder = null;
  let activeOrders = null;
  let cartState = null;
  let checkoutSummary = null;
  let quantityOptions = null;

  for (const { name, result } of toolResults) {
    if (!result || result.success === false) continue;

    if (['search_food_item', 'get_menu_items', 'get_popular_items', 'get_personalized_recommendations', 'get_favourite_items'].includes(name)) {
      const items = (result.items && result.items.length > 0) ? result.items : (result.alternatives || []);
      if (items.length > 0) {
        recommendedItems = items.slice(0, 8).map(it => ({
          id: it.id || it.itemId || '',
          canteenId: it.canteenId || result.canteenId || '',
          canteenName: it.canteenName || result.canteenName || '',
          name: it.name || '',
          price: Number(it.price) || 0,
          category: it.category || 'QUICK_ORDER',
          imageUrl: it.imageUrl || '',
          prepTime: it.prepTime || '5-7 min',
          rating: Number(it.rating) || 4.5,
          available: it.available !== false && it.isAvailable !== false,
        }));
      }
    }

    if (name === 'get_order_status_summary') {
      if (result.scenario === 'SINGLE_ACTIVE_ORDER' && result.order) {
        trackedOrder = result.order;
        activeOrders = [result.order];
      } else if (result.scenario === 'MULTIPLE_ACTIVE_ORDERS' && Array.isArray(result.orders)) {
        activeOrders = result.orders;
        trackedOrder = null;
      } else if (result.scenario === 'NO_ACTIVE_ORDERS') {
        activeOrders = [];
        trackedOrder = null;
      }
    }

    if (name === 'get_order_tracking' && result.found) {
      trackedOrder = result;
    }

    if (name === 'manage_cart' || name === 'get_cart_details') {
      cartState = {
        isEmpty: Boolean(result.isEmpty),
        canteenId: result.canteenId || '',
        canteenName: result.canteenName || '',
        itemCount: result.itemCount || 0,
        items: result.items || [],
        itemsSubtotal: result.itemsSubtotal ?? result.subtotal ?? 0,
        packagingCharge: result.packagingCharge ?? 0,
        taxAmount: result.taxAmount ?? 0,
        totalAmount: result.totalAmount ?? 0,
      };
    }

    if (name === 'initiate_checkout' && result.readyForConfirmation && result.checkoutSummary) {
      checkoutSummary = result.checkoutSummary;
    }
  }

  const lowerReply = (replyText || '').toLowerCase();
  if (/how many|what quantity|how much would you like|quantity/i.test(lowerReply) && !checkoutSummary) {
    quantityOptions = ['1', '2', '3'];
  }

  return {
    recommendedItems,
    trackedOrder,
    activeOrders,
    cartState,
    checkoutSummary,
    quantityOptions,
  };
}

/**
 * Calls Gemini generateContent with timeout and one transient retry on 503/429.
 */
async function callGeminiWithRetry(endpoint, body) {
  for (let attempt = 0; attempt < 2; attempt++) {
    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);
    try {
      const response = await fetch(endpoint, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
        signal: controller.signal,
      });
      clearTimeout(timeoutId);

      if ((response.status === 503 || response.status === 429) && attempt === 0) {
        await new Promise(r => setTimeout(r, 600));
        continue;
      }
      return response;
    } catch (err) {
      clearTimeout(timeoutId);
      if (err.name !== 'AbortError' && attempt === 0) {
        await new Promise(r => setTimeout(r, 400));
        continue;
      }
      throw err;
    }
  }
}

/**
 * Executes multi-round Gemini tool calling and returns the final reply + executed tools + structured UI data.
 */
async function runGeminiConversation({
  userMessage,
  verifiedContext,
  conversationHistory = [],
  authenticatedStudent = {},
  requestContext = {},
}) {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey || apiKey.trim() === '' || apiKey === 'your-gemini-api-key') {
    return {
      reply: 'MunchMate AI is not configured on the server right now. Please contact support at quickbite.connecting@gmail.com.',
      modelUsed: 'unconfigured',
      toolCallsExecuted: [],
      uiData: {},
      serviceUnavailable: true,
    };
  }

  const configuredModel = process.env.GEMINI_MODEL || DEFAULT_MODEL;
  const modelCandidateList = [configuredModel, ...FALLBACK_MODELS]
    .filter((m, i, arr) => m && arr.indexOf(m) === i);

  const requestPayload = buildPayload({
    userMessage,
    verifiedContext,
    conversationHistory,
    includeTools: true,
  });

  const toolCallsExecuted = [];
  const toolResultsCollected = [];

  for (const model of modelCandidateList) {
    const endpoint = `${GEMINI_API_BASE}/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(apiKey)}`;

    try {
      let currentContents = [...requestPayload.contents];

      for (let round = 0; round < MAX_TOOL_ROUNDS; round++) {
        const response = await callGeminiWithRetry(endpoint, {
          systemInstruction: requestPayload.systemInstruction,
          contents: currentContents,
          generationConfig: requestPayload.generationConfig,
          tools: round < MAX_TOOL_ROUNDS - 1 ? requestPayload.tools : undefined,
        });

        if (!response || !response.ok) {
          const errText = response ? await response.text().catch(() => '') : 'No response';
          console.warn(`[GeminiService] Model ${model} returned ${response?.status}: ${errText.slice(0, 160)}`);
          break;
        }

        const data = await response.json();
        const candidate = data.candidates?.[0];
        const parts = candidate?.content?.parts || [];
        const functionCallParts = parts.filter(p => p.functionCall);

        if (functionCallParts.length > 0) {
          const functionResponses = [];

          for (const fcPart of functionCallParts) {
            const { name, args } = fcPart.functionCall;
            toolCallsExecuted.push({ name, args: args || {} });

            const toolResult = await executeTool({
              toolName: name,
              args: args || {},
              authenticatedStudent,
              requestContext,
            });

            toolResultsCollected.push({ name, result: toolResult });
            functionResponses.push({
              functionResponse: {
                name,
                response: toolResult,
              },
            });
          }

          // Preserve exact model parts (including thoughtSignature & id for Gemini 3+)
          currentContents = [
            ...currentContents,
            {
              role: 'model',
              parts,
            },
            {
              role: 'user',
              parts: functionResponses,
            },
          ];
          continue;
        }

        const replyText = parts.map(p => p.text || '').join('').trim();
        if (replyText) {
          const uiData = extractUiDataFromTools(toolResultsCollected, replyText);
          const hasDbError = toolResultsCollected.some(t => t.result && t.result.dbError === true);
          return {
            reply: replyText,
            modelUsed: model,
            toolCallsExecuted,
            uiData,
            serviceUnavailable: hasDbError,
          };
        }
        break;
      }
    } catch (err) {
      console.warn(`[GeminiService] Error with ${model}: ${err.message}`);
    }
  }

  return {
    reply: "I'm having trouble connecting to the AI assistant right now. Please try again in a few seconds.",
    modelUsed: 'unavailable',
    toolCallsExecuted,
    uiData: extractUiDataFromTools(toolResultsCollected, ''),
    serviceUnavailable: true,
  };
}

/**
 * Standard non-streaming AI response.
 */
async function generateAiResponse(params) {
  return await runGeminiConversation(params);
}

/**
 * Streaming AI response over SSE (runs full multi-round tool calling first, emits metadata, then streams text chunks).
 */
async function streamAiResponse({ onMeta, onChunk, ...params }) {
  const result = await runGeminiConversation(params);
  if (onMeta) {
    onMeta(result.uiData || {});
  }
  const words = (result.reply || '').split(/(\s+)/);
  for (const token of words) {
    if (token && onChunk) {
      onChunk(token);
      if (token.trim()) {
        await new Promise(r => setTimeout(r, 10));
      }
    }
  }
  return result;
}

module.exports = {
  generateAiResponse,
  streamAiResponse,
  sanitizeConversationHistory,
};
