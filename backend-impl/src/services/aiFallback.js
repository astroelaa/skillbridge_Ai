/**
 * SkillBridge AI — the ONE scripted matcher.
 *
 * WHY THIS FILE EXISTS
 *
 * The prototype had TWO copies of the same keyword matcher: one in the chat
 * page and one in the services module. They had already drifted, so the same
 * question got two different sentences depending on which surface asked. That
 * is the defect this file removes: there is exactly ONE matcher now, and BOTH
 * surfaces — the page-like panel and the floating panel — go through it.
 *
 * WHAT IT IS
 *
 * A pure function over a small, invented corpus of scripted answers. It has:
 *
 *   • no imports at all — not React, not the network, not the store;
 *   • no knowledge of the API, of the token, of the mode or of the deployment;
 *   • no side effect of any kind: the same question always gets the same
 *     sentence, and asking twice changes nothing.
 *
 * So it can be used as the answer of a demo build, of a guest, of an outage
 * and of a rate-limit refusal, and the two surfaces can never disagree.
 *
 * THE CORPUS IS A PLACEHOLDER
 *
 * The answers below are invented for the sandbox. They are short, honest
 * sentences about made-up subjects; they are not the product's copy and they
 * are not advice. A real deployment replaces this file's corpus with the
 * product's own — the module's SHAPE is the contract, the sentences are not.
 *
 * THE LABELS
 *
 * The prototype note and the prototype badge are here too, because they are
 * the honesty contract of the assistant: while the assistant is scripted,
 * the note and the badge are rendered, and a fallback answer is never
 * presented as a model answer.
 */

/**
 * The note that is shown while the assistant is scripted.
 *
 * It is shown whatever the answer came from, because a scripted answer and a
 * model answer are not the same thing and the person reading has to know
 * which one they are looking at.
 */
export const PROTOTYPE_NOTE =
  "This sandbox assistant answers from a small scripted corpus that ships with the browser. It is not a live model, and the answer you read is an example rather than advice.";

/** The badge that is shown while the assistant is scripted. */
export const PROTOTYPE_BADGE = "Prototype";

/** The longer form of the badge, for the places that have room for it. */
export const PROTOTYPE_BADGE_LABEL = "Prototype · scripted responses";

/**
 * The quick prompts.
 *
 * They are grouped by topic, the way the prototype grouped them, and they are
 * invented for the sandbox. A real deployment takes the topics from the
 * catalogue (`GET /api/ai/topics`) and never from here.
 */
export const SAMPLE_PROMPTS = {
  default: [
    "How do I read a nautical chart?",
    "Why does my loaf come out flat?",
    "What is the simplest portrait setup?",
    "How often should I water a potted plant?",
  ],
  Sailing: [
    "How do I read a nautical chart?",
    "What is a tack in sailing?",
    "How do I reef a sail in a strong wind?",
    "What does the weather forecast at the barometer mean?",
  ],
  "Bread baking": [
    "Why does my loaf come out flat?",
    "How much yeast do I need for a small loaf?",
    "Why does my crust burn before the crumb is ready?",
    "How do I keep a baked loaf soft for two days?",
  ],
  Photography: [
    "What is the simplest portrait setup?",
    "How do I shoot indoors without flash?",
    "Why is my photo blurry in low light?",
    "What is a focal length good for portraits?",
  ],
  Gardening: [
    "How often should I water a potted plant?",
    "How do I tell whether my soil drains?",
    "What is a good first plant for a beginner?",
    "When should I prune a shrub?",
  ],
};

/**
 * The corpus.
 *
 * Each entry is a topic, the words that lead to it and one sentence. The
 * order is the order of the lookup: the first entry whose words are in the
 * question wins, and a topic that names an entry wins over the last entry.
 */
const CORPUS = [
  {
    topic: "Sailing",
    words: /\b(sail|sailing|boat|rudder|rigging|tack|reef|nautical|chart|harbour|harbor|barometer|buoy)\b/i,
    answer:
      "A boat is moved by pushing water aside, not by pulling itself forward, so a hull that is narrow and smooth goes further than a flat one. Read the chart before the wind: the depth markings and the tide tell you more than the weather does.",
  },
  {
    topic: "Bread baking",
    words: /\b(bread|bake|baking|loaf|sourdough|yeast|crumb|crust|flour|oven|prove|proving)\b/i,
    answer:
      "Bread is a negotiation between flour, water, salt and time, and the dough tells you which one is out of balance: a flat loaf is usually too little structure, and a pale crust is usually too little heat or too little time.",
  },
  {
    topic: "Photography",
    words: /\b(photo|photograph|photography|camera|lens|portrait|exposure|aperture|shutter|iso|flash|light)\b/i,
    answer:
      "Start with one lens, one light and one subject, and change one thing at a time. A blurry picture in low light is a short exposure, and a short exposure is either a wider aperture, a slower shutter or more light.",
  },
  {
    topic: "Gardening",
    words: /\b(garden|gardening|plant|plants|soil|water|watering|compost|pot|potting|seed|seeds|prune|pruning|leaf|leaves)\b/i,
    answer:
      "Water the soil and not the leaves, and check it with a finger before you water again: an inch below the surface, dry means water, damp means wait. Most houseplants die of too much water far more often than of too little.",
  },
];

/** The answer for a question that matches nothing in the corpus. */
const DEFAULT_ANSWER =
  "That one is not in the scripted corpus yet, so here is the general shape of a good answer: say what the question is really asking for, give one concrete step, and name the thing that would change the answer. A scripted answer is an example, not advice.";

/**
 * The matcher.
 *
 * The question decides the answer, and the topic decides it only when the
 * question says nothing the corpus recognises. Two surfaces that ask the same
 * question therefore get the same sentence, which is the whole point of this
 * module.
 *
 * @param {string} question  what the person asked
 * @param {string} [topic]   the topic they are in, if any
 * @returns {string} the scripted answer
 */
export function matchScriptedAnswer(question, topic = "") {
  const text = typeof question === "string" ? question : "";
  const asked = text.trim();

  for (const entry of CORPUS) {
    if (entry.words.test(asked)) return entry.answer;
  }

  const wanted = typeof topic === "string" ? topic.trim() : "";
  if (wanted) {
    for (const entry of CORPUS) {
      if (entry.topic.toLowerCase() === wanted.toLowerCase()) return entry.answer;
    }
  }

  return DEFAULT_ANSWER;
}

export default {
  PROTOTYPE_NOTE,
  PROTOTYPE_BADGE,
  PROTOTYPE_BADGE_LABEL,
  SAMPLE_PROMPTS,
  matchScriptedAnswer,
};
