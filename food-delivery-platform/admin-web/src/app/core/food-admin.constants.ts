/** Where Rider_Web mounts this remote (its app-routing-module.ts: path 'food'). The standalone app (ng serve) mounts it at the root. */
export const FOOD_MOUNT_PATH = "/food";
export const FOOD_STANDALONE_BASE_PATH = "";

/**
 * Where the portal's session lives. Rider_Web owns sign-in (UAM) and writes the access token to localStorage under this key
 * (the same key the other remotes read); the console only reads it, so a sign-out or refresh in the host is seen here without
 * any message passing. Standalone (ng serve), a developer pastes a token under this key.
 */
export const HOST_ACCESS_TOKEN_KEY = "access_token";

/** Shown when the food API refuses the portal's token (401 or 403). */
export const FOOD_ACCESS_DENIED_MESSAGE =
  "Your portal session cannot use the food admin; sign in again or ask a platform administrator.";

/** Fonts of the food console (Inter and the rounded Material icons), added to the page once when the remote opens. */
export const FOOD_FONTS_STYLESHEET_ID = "food-admin-fonts";
export const FOOD_FONTS_STYLESHEET_URL =
  "https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700;800&family=Material+Icons+Round&display=swap";
