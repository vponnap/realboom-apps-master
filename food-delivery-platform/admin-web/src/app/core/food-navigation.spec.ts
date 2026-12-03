import { TestBed } from "@angular/core/testing";
import { provideRouter, Router } from "@angular/router";
import { FOOD_BASE_PATH, FoodNavigation, foodCommands } from "./food-navigation";

describe("foodCommands", () => {
  it("starts at the root when the console runs on its own", () => {
    expect(foodCommands("", ["orders", "7"])).toEqual(["/", "orders", "7"]);
  });

  it("starts at the mount path when the console runs inside the host", () => {
    expect(foodCommands("/food", ["orders", "7"])).toEqual(["/food", "orders", "7"]);
    expect(foodCommands("/food", [])).toEqual(["/food"]);
  });
});

describe("FoodNavigation", () => {
  function navigation(basePath?: string): FoodNavigation {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        ...(basePath === undefined ? [] : [{ provide: FOOD_BASE_PATH, useValue: basePath }]),
        FoodNavigation,
      ],
    });
    return TestBed.inject(FoodNavigation);
  }

  it("defaults to the standalone root, not embedded", () => {
    const nav = navigation();

    expect(nav.basePath).toBe("");
    expect(nav.embedded).toBe(false);
    expect(nav.link("profile")).toEqual(["/", "profile"]);
  });

  it("builds links under the mount path inside the host", () => {
    const nav = navigation("/food");

    expect(nav.embedded).toBe(true);
    expect(nav.link("dashboard")).toEqual(["/food", "dashboard"]);
    expect(nav.link("orders", "7", "edit")).toEqual(["/food", "orders", "7", "edit"]);
  });

  it("navigates with those commands", async () => {
    const nav = navigation("/food");
    const navigate = vi.spyOn(TestBed.inject(Router), "navigate").mockResolvedValue(true);

    await nav.go("notifications", "send");

    expect(navigate).toHaveBeenCalledWith(["/food", "notifications", "send"]);
  });
});
