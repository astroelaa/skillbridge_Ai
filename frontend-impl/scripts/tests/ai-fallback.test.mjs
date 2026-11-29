/**
 * The scripted matcher — the labels and the corpus.
 *
 * The matcher is the module both surfaces share, so its rules are worth
 * asserting on their own: the same question always gets the same sentence,
 * and a blank question gets a sentence and not a crash.
 */

import assert from "node:assert/strict";
import test from "node:test";

import {
  PROTOTYPE_BADGE,
  PROTOTYPE_BADGE_LABEL,
  PROTOTYPE_NOTE,
  SAMPLE_PROMPTS,
  matchScriptedAnswer,
} from "../../src/services/aiFallback.js";

test("the matcher is deterministic", () => {
  const first = matchScriptedAnswer("How do I read a nautical chart?", "Sailing");
  const second = matchScriptedAnswer("how do I read a nautical chart?", "Sailing");

  assert.equal(first, second);
  assert.ok(first.length > 0);
});

test("the matcher answers a blank question instead of crashing", () => {
  assert.equal(typeof matchScriptedAnswer("", ""), "string");
  assert.equal(typeof matchScriptedAnswer(null, null), "string");
  assert.ok(matchScriptedAnswer("", "").length > 0);
});

test("the matcher uses the topic when the question says nothing it knows", () => {
  const sailing = matchScriptedAnswer("tell me something", "Sailing");
  const gardening = matchScriptedAnswer("tell me something", "Gardening");

  assert.notEqual(sailing, gardening);
  assert.equal(sailing, matchScriptedAnswer("tell me something", "Sailing"));
});

test("the labels are there and they are words", () => {
  assert.ok(PROTOTYPE_NOTE.length > 20);
  assert.ok(PROTOTYPE_BADGE.length > 0);
  assert.ok(PROTOTYPE_BADGE_LABEL.length > 0);
  assert.ok(/prototype/i.test(PROTOTYPE_BADGE_LABEL));
});

test("the sample prompts are grouped by topic", () => {
  assert.ok(Array.isArray(SAMPLE_PROMPTS.default));
  assert.ok(SAMPLE_PROMPTS.default.length > 0);
  for (const [topic, prompts] of Object.entries(SAMPLE_PROMPTS)) {
    assert.ok(Array.isArray(prompts), `${topic} has a list of prompts`);
    assert.ok(prompts.length > 0, `${topic} has at least one prompt`);
    for (const prompt of prompts) {
      assert.equal(typeof prompt, "string");
      assert.ok(prompt.length > 0);
    }
  }
});
