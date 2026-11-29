/**
 * SkillBridge — where the API lives
 *
 * WHY THIS IS A FILE OF ITS OWN
 *
 * The base URL used to be read straight off `import.meta.env` where the
 * services are loaded. That is fine in a browser — Vite puts the variables of
 * the build into `import.meta.env` — but `import.meta.env` does not exist
 * outside a browser at all, so the whole service module threw the moment
 * anything tried to load it: a unit test could not even look at the chat
 * service. Keeping the rule here, in a plain function, means the same
 * question can be asked with or without an environment.
 *
 * THE RULE ITSELF DOES NOT CHANGE
 *
 * The production URL still comes from VITE_API_URL, and the default is still
 * the "/api" the app has always used — so with no VITE_API_URL set, Vite
 * behaves exactly as it did before this file existed.
 */

/**
 * The base URL to talk to.
 *
 * `env` is the environment to read: in the browser that is `import.meta.env`,
 * and outside it there is none at all. A missing, empty or blank value means
 * "use the default".
 */
export function apiBaseUrl(env) {
  const value = env && typeof env.VITE_API_URL === "string" ? env.VITE_API_URL.trim() : "";
  return value || "/api";
}

export default { apiBaseUrl };
