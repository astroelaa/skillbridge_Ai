/**
 * SkillBridge — is this build the demo?
 *
 * WHY THIS IS A FILE OF ITS OWN
 *
 * The same question has to be asked in two places — the screen that offers the
 * demo tools, and the store that carries them out — and both have to get the
 * same answer. A rule that lives in the screen is a rule the console can
 * ignore, so the answer belongs to the store, and the screen reads it from
 * here.
 *
 * It is a plain function that takes the environment, exactly like
 * `apiBaseUrl` in `apiConfig.js`: outside a browser there is no
 * `import.meta.env` at all, and the test runner imports the application's
 * source files directly. So the question can be asked with an environment or
 * without one.
 *
 * THE TWO THINGS THAT HAVE TO BE TRUE
 *
 * 1. `VITE_DEMO_MODE` has to say "true". A missing, blank or misspelled value
 *    means the demo is OFF — there is no reading of the environment in which
 *    "I did not say" turns into "yes".
 *
 * 2. The BUILD has to be the demo build. `.env.local` is read in EVERY mode
 *    and it belongs to the developer who wrote it, so a stray
 *    `VITE_DEMO_MODE=true` in that file would otherwise switch the demo on in
 *    a production build. The mode is the second half of the answer: the demo
 *    is on only in the build that asked for it by name.
 *
 * So: `npm run dev:demo` and `npm run build:demo` (mode "demo") can turn it
 * on, and nothing else can.
 */

/**
 * The environment of this build.
 *
 * In a browser it is Vite's `import.meta.env`. Outside a browser there is none,
 * and every question below is answered "no".
 */
let environment = null;

/** The environment the build runs in. */
export function currentEnvironment() {
  if (environment) return environment;
  return typeof import.meta !== "undefined" ? import.meta.env : undefined;
}

/**
 * THE ANSWER THE TESTS GIVE.
 *
 * The test runner imports the application's source files directly, so there is
 * no `import.meta.env` there to ask. This is the seam the tests use to answer
 * the question "what does a demo build say?" with a given environment.
 *
 * The browser never calls it — the application asks `demoMode()` and gets the
 * environment of its own build. And the client is not a security boundary in
 * any case: what a reset can touch is the browser it runs in, and the reset
 * itself is still refused to anybody but the demo administrator.
 */
export function setDemoEnvironment(env) {
  environment = env || null;
}

/**
 * Is Demo Mode on?
 *
 * `env` is the environment to read: in the browser that is the build's own,
 * and in a test it is whatever the test hands over.
 */
export function demoMode(env = currentEnvironment()) {
  const source = env || {};

  const raw =
    typeof source.VITE_DEMO_MODE === "string"
      ? source.VITE_DEMO_MODE.trim().toLowerCase()
      : "";
  if (raw !== "true") return false;

  return source.MODE === "demo";
}

/**
 * IS THIS BUILD THE PRODUCTION ONE?
 *
 * `demoMode()` answers "are the DEMO TOOLS switched on?" — the demo panel, the
 * reset, the seeded accounts. This one answers a different question: "is this
 * the build that goes to the public?".
 *
 * The two are not the same, and the difference matters:
 *
 *  - the production build is `npm run build` (the mode of the bundle is
 *    "production"), and it is the only build that may NOT behave like the
 *    Demo: a printed credential, a row of the catalogue or a local mutation
 *    presented as a real one is a lie in that build and nowhere else;
 *  - the development build (`npm run dev`) and the demo build
 *    (`npm run dev:demo`, `npm run build:demo`) are the builds a developer
 *    works in, and they keep the Demo exactly as it is.
 *
 * So the rule is: outside the demo build, nothing of the Demo is presented as
 * real — but the development build is not the public one and is not treated as
 * if it were.
 *
 * The question is asked of the environment of THIS build, which a test can
 * answer with `setDemoEnvironment({ MODE: "production" })`. A test process
 * that says nothing at all is a development build, and keeps the Demo.
 *
 * @param {object} [env] the environment to read; the build's own by default
 * @returns {boolean} true when this build is the production one
 */
export function productionBuild(env = currentEnvironment()) {
  const source = env || {};
  const mode = typeof source.MODE === "string" ? source.MODE.trim().toLowerCase() : "";
  return mode === "production";
}

export default { demoMode, productionBuild, currentEnvironment, setDemoEnvironment };
