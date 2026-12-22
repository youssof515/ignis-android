// Deno tests for the pure helpers (no network, no secrets). Run from the repo root:
//   deno test supabase/functions/scan-food/lib_test.ts

import { assertEquals, assertStrictEquals } from "jsr:@std/assert@1";
import {
  base64DecodedLength,
  geminiErrorSummary,
  geminiFailure,
  geminiRequest,
  looksLikeJpeg,
  MAX_GRAMS,
  MAX_ITEMS,
  MAX_OUTPUT_TOKENS,
  parseGeminiResponse,
  parseThinkingBudget,
  sanitizeItem,
  sanitizeItems,
} from "./lib.ts";

/** A generateContent response whose answer text is `text`. */
function geminiAnswer(text: string, finishReason = "STOP", extraParts: unknown[] = []) {
  return { candidates: [{ finishReason, content: { role: "model", parts: [...extraParts, { text }] } }] };
}

// --- sanitizeItem ---------------------------------------------------------------------

Deno.test("sanitizeItem keeps a good item and rounds grams", () => {
  assertEquals(sanitizeItem({ name: "Hummus", grams: 120.4, confidence: "high" }), {
    name: "Hummus",
    grams: 120,
    confidence: "high",
  });
});

Deno.test("sanitizeItem drops bad grams", () => {
  for (const grams of [0, -5, NaN, Infinity, "abc", null, undefined, {}]) {
    assertStrictEquals(sanitizeItem({ name: "Rice", grams, confidence: "high" }), null, `grams=${String(grams)}`);
  }
});

Deno.test("sanitizeItem accepts numeric strings and clamps grams to 1..3000", () => {
  assertEquals(sanitizeItem({ name: "Rice", grams: "150", confidence: "medium" })?.grams, 150);
  assertEquals(sanitizeItem({ name: "Rice", grams: 9999, confidence: "medium" })?.grams, MAX_GRAMS);
  assertEquals(sanitizeItem({ name: "Rice", grams: 0.3, confidence: "medium" })?.grams, 1);
});

Deno.test("sanitizeItem drops names that are too short or too long", () => {
  assertStrictEquals(sanitizeItem({ name: "x", grams: 50, confidence: "high" }), null);
  assertStrictEquals(sanitizeItem({ name: "   ", grams: 50, confidence: "high" }), null);
  assertStrictEquals(sanitizeItem({ name: "a".repeat(81), grams: 50, confidence: "high" }), null);
  assertEquals(sanitizeItem({ name: "a".repeat(80), grams: 50, confidence: "high" })?.name.length, 80);
  assertStrictEquals(sanitizeItem({ name: 42, grams: 50, confidence: "high" }), null);
  assertStrictEquals(sanitizeItem("hummus"), null);
  assertStrictEquals(sanitizeItem(null), null);
});

Deno.test("sanitizeItem replaces control characters and collapses spaces", () => {
  assertEquals(sanitizeItem({ name: "  pita\n\tbread\u0000 ", grams: 60, confidence: "high" })?.name, "pita bread");
});

Deno.test("sanitizeItem falls back to low confidence", () => {
  for (const confidence of ["HIGH", "sure", "", 1, null, undefined]) {
    assertEquals(sanitizeItem({ name: "Rice", grams: 100, confidence })?.confidence, "low", `confidence=${String(confidence)}`);
  }
  assertEquals(sanitizeItem({ name: "Rice", grams: 100, confidence: "medium" })?.confidence, "medium");
});

// --- sanitizeItems: merge + < 5 g -----------------------------------------------------------

Deno.test("sanitizeItems merges the same lowercase name: grams summed, lower confidence, first name kept", () => {
  const items = sanitizeItems([
    { name: "Cherry tomatoes", grams: 40, confidence: "high" },
    { name: "hummus", grams: 150, confidence: "high" },
    { name: "cherry tomatoes", grams: 30, confidence: "medium" },
  ]);
  assertEquals(items, [
    { name: "Cherry tomatoes", grams: 70, confidence: "medium" },
    { name: "hummus", grams: 150, confidence: "high" },
  ]);
});

Deno.test("sanitizeItems caps merged grams at 3000", () => {
  const items = sanitizeItems([
    { name: "rice", grams: 2000, confidence: "high" },
    { name: "Rice", grams: 2000, confidence: "low" },
  ]);
  assertEquals(items, [{ name: "rice", grams: MAX_GRAMS, confidence: "low" }]);
});

Deno.test("sanitizeItems drops items under 5 g (after merging)", () => {
  const items = sanitizeItems([
    { name: "parsley", grams: 3, confidence: "high" },
    { name: "lemon wedge", grams: 4.4, confidence: "high" }, // rounds to 4
    { name: "olive oil", grams: 3, confidence: "low" },
    { name: "olive oil", grams: 3, confidence: "low" }, // merged: 6 g, kept
    { name: "salt", grams: 5, confidence: "medium" }, // exactly 5 g, kept
  ]);
  assertEquals(items, [
    { name: "olive oil", grams: 6, confidence: "low" },
    { name: "salt", grams: 5, confidence: "medium" },
  ]);
});

Deno.test("sanitizeItems keeps at most 8 items and drops invalid ones", () => {
  const raw = Array.from({ length: 12 }, (_, i) => ({ name: `food ${i}`, grams: 50, confidence: "high" }));
  raw.splice(1, 0, { name: "x", grams: 50, confidence: "high" });
  const items = sanitizeItems(raw)!;
  assertEquals(items.length, MAX_ITEMS);
  assertEquals(items[0].name, "food 0");
  assertEquals(items[1].name, "food 1");
});

Deno.test("sanitizeItems returns null for a non-list", () => {
  assertStrictEquals(sanitizeItems({ name: "rice" }), null);
  assertStrictEquals(sanitizeItems(undefined), null);
  assertEquals(sanitizeItems([]), []);
});

// --- parseGeminiResponse ----------------------------------------------------------------

Deno.test("parseGeminiResponse reads a valid answer", () => {
  const items = parseGeminiResponse(
    geminiAnswer(JSON.stringify({ items: [{ name: "chicken shawarma sandwich", grams: 250, confidence: "high" }] })),
  );
  assertEquals(items, [{ name: "chicken shawarma sandwich", grams: 250, confidence: "high" }]);
});

Deno.test("parseGeminiResponse returns null for malformed JSON", () => {
  assertStrictEquals(parseGeminiResponse(geminiAnswer('{"items": [ {"name": "rice"')), null);
  assertStrictEquals(parseGeminiResponse(geminiAnswer("not json")), null);
  assertStrictEquals(parseGeminiResponse(geminiAnswer("")), null);
  assertStrictEquals(parseGeminiResponse(geminiAnswer("null")), null);
  assertStrictEquals(parseGeminiResponse(geminiAnswer(JSON.stringify({ foods: [] }))), null);
  assertStrictEquals(parseGeminiResponse({}), null);
  assertStrictEquals(parseGeminiResponse(null), null);
  assertStrictEquals(parseGeminiResponse({ candidates: [] }), null);
});

Deno.test("parseGeminiResponse skips thought parts", () => {
  const items = parseGeminiResponse(
    geminiAnswer(JSON.stringify({ items: [{ name: "hummus", grams: 150, confidence: "medium" }] }), "STOP", [
      { text: "Let me think about the plate…", thought: true },
    ]),
  );
  assertEquals(items, [{ name: "hummus", grams: 150, confidence: "medium" }]);
});

Deno.test("parseGeminiResponse returns null when the answer was cut off or blocked", () => {
  const text = JSON.stringify({ items: [{ name: "hummus", grams: 150, confidence: "medium" }] });
  assertStrictEquals(parseGeminiResponse(geminiAnswer(text, "MAX_TOKENS")), null);
  assertStrictEquals(parseGeminiResponse(geminiAnswer(text, "SAFETY")), null);
});

Deno.test("parseGeminiResponse: an empty list is a valid answer", () => {
  assertEquals(parseGeminiResponse(geminiAnswer(JSON.stringify({ items: [] }))), []);
});

// --- base64 + JPEG ------------------------------------------------------------------------

Deno.test("base64DecodedLength matches the real decoded size", () => {
  for (const n of [0, 1, 2, 3, 4, 5, 100, 1000]) {
    const bytes = new Uint8Array(n).map((_, i) => i % 256);
    const b64 = btoa(String.fromCharCode(...bytes));
    assertEquals(base64DecodedLength(b64), n, `n=${n}`);
  }
});

Deno.test("looksLikeJpeg checks the FF D8 FF start", () => {
  assertEquals(looksLikeJpeg(new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0x00])), true);
  assertEquals(looksLikeJpeg(new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d])), false); // PNG
  assertEquals(looksLikeJpeg(new Uint8Array([0xff, 0xd8, 0xff])), false); // too short
  assertEquals(looksLikeJpeg(new Uint8Array([])), false);
});

// --- configuration helpers ---------------------------------------------------------------

Deno.test("parseThinkingBudget: unset, valid, invalid", () => {
  assertStrictEquals(parseThinkingBudget(undefined), null);
  assertStrictEquals(parseThinkingBudget(""), null);
  assertStrictEquals(parseThinkingBudget("  "), null);
  assertStrictEquals(parseThinkingBudget("0"), 0);
  assertStrictEquals(parseThinkingBudget("1024"), 1024);
  assertStrictEquals(parseThinkingBudget("-1"), -1);
  assertStrictEquals(parseThinkingBudget("-2"), "invalid");
  assertStrictEquals(parseThinkingBudget("40000"), "invalid");
  assertStrictEquals(parseThinkingBudget("1.5"), "invalid");
  assertStrictEquals(parseThinkingBudget("abc"), "invalid");
});

Deno.test("geminiRequest sends thinkingConfig only when a budget is set, and 4096 output tokens", () => {
  // deno-lint-ignore no-explicit-any
  const without = geminiRequest("AAAA", null) as any;
  assertEquals(without.generationConfig.maxOutputTokens, MAX_OUTPUT_TOKENS);
  assertEquals("thinkingConfig" in without.generationConfig, false);
  // deno-lint-ignore no-explicit-any
  const withBudget = geminiRequest("AAAA", 512) as any;
  assertEquals(withBudget.generationConfig.thinkingConfig, { thinkingBudget: 512 });
  assertEquals(withBudget.contents[0].parts[0].inlineData, { mimeType: "image/jpeg", data: "AAAA" });
});

Deno.test("geminiErrorSummary keeps status, reason codes and a short clean message", () => {
  const badKey = {
    error: {
      code: 400,
      message: "API key not valid. Please pass a valid API key.",
      status: "INVALID_ARGUMENT",
      details: [{ "@type": "type.googleapis.com/google.rpc.ErrorInfo", reason: "API_KEY_INVALID" }],
    },
  };
  assertEquals(
    geminiErrorSummary(badKey),
    "INVALID_ARGUMENT | API_KEY_INVALID | API key not valid. Please pass a valid API key.",
  );
  const budget = { error: { message: "Budget 0 is invalid. This model only works in thinking mode.", status: "INVALID_ARGUMENT" } };
  assertEquals(geminiErrorSummary(budget), "INVALID_ARGUMENT | Budget 0 is invalid. This model only works in thinking mode.");
  // long key- or data-like runs are cut out, the message is capped
  const leaky = { error: { message: `bad value AIzaSyD${"x".repeat(40)} here ${"word ".repeat(60)}` } };
  const summary = geminiErrorSummary(leaky);
  assertEquals(summary.includes("AIza"), false);
  assertEquals(summary.length <= 160, true);
  assertEquals(geminiErrorSummary(null), "unknown");
  assertEquals(geminiErrorSummary({ error: "nope" }), "unknown");
  assertEquals(geminiErrorSummary({}), "unknown");
});

Deno.test("geminiFailure: 429 and 503 are busy, everything else unavailable", () => {
  assertEquals(geminiFailure(429), "ai_busy");
  assertEquals(geminiFailure(503), "ai_busy");
  assertEquals(geminiFailure(400), "ai_unavailable");
  assertEquals(geminiFailure(500), "ai_unavailable");
  assertEquals(geminiFailure(404), "ai_unavailable");
});
