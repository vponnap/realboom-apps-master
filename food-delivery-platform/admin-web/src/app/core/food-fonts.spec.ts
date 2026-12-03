import { FOOD_FONTS_STYLESHEET_ID, FOOD_FONTS_STYLESHEET_URL } from "./food-admin.constants";
import { ensureFoodFonts } from "./food-fonts";

describe("ensureFoodFonts", () => {
  afterEach(() => document.getElementById(FOOD_FONTS_STYLESHEET_ID)?.remove());

  it("adds the console's font stylesheet to the page", () => {
    ensureFoodFonts(document);

    const link = document.getElementById(FOOD_FONTS_STYLESHEET_ID) as HTMLLinkElement;
    expect(link.rel).toBe("stylesheet");
    expect(link.href).toBe(FOOD_FONTS_STYLESHEET_URL);
  });

  it("adds it only once, however often the console opens", () => {
    ensureFoodFonts(document);
    ensureFoodFonts(document);

    expect(document.querySelectorAll(`#${FOOD_FONTS_STYLESHEET_ID}`)).toHaveLength(1);
  });
});
