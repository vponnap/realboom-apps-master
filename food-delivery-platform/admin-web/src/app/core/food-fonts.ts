import { FOOD_FONTS_STYLESHEET_ID, FOOD_FONTS_STYLESHEET_URL } from "./food-admin.constants";

/**
 * Adds the console's fonts (Inter, rounded Material icons) to the page once. The host page (Rider_Web) does not load them, and
 * a remote cannot ship a global stylesheet of its own, so the console asks for them when it opens.
 */
export function ensureFoodFonts(doc: Document): void {
  if (doc.getElementById(FOOD_FONTS_STYLESHEET_ID)) return;
  const link = doc.createElement("link");
  link.id = FOOD_FONTS_STYLESHEET_ID;
  link.rel = "stylesheet";
  link.href = FOOD_FONTS_STYLESHEET_URL;
  doc.head.appendChild(link);
}
