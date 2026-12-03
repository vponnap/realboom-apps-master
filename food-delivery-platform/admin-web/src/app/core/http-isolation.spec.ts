import { TestBed } from "@angular/core/testing";
import { HttpClient, provideHttpClient, withInterceptors } from "@angular/common/http";
import { HttpTestingController, provideHttpClientTesting } from "@angular/common/http/testing";
import { MatSnackBar } from "@angular/material/snack-bar";
import { provideRouter, Router } from "@angular/router";
import { environment } from "./environment";
import { errorInterceptor } from "./error.interceptor";
import { FOOD_ACCESS_DENIED_MESSAGE, HOST_ACCESS_TOKEN_KEY } from "./food-admin.constants";
import { isFoodApiRequest } from "./food-api";
import { FOOD_BASE_PATH, FoodNavigation } from "./food-navigation";
import { hostTokenInterceptor, readHostToken } from "./host-token.interceptor";

const API = `${environment.apiUrl}/admin/orders`;
const OTHER = "https://ops.pasupukumkuma.net/api/v1/uam/users";

describe("the console's HTTP interceptors (shared page with Rider_Web)", () => {
  let http: HttpClient;
  let controller: HttpTestingController;
  const snack = { open: vi.fn() };

  beforeEach(() => {
    localStorage.clear();
    snack.open.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([hostTokenInterceptor, errorInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: FOOD_BASE_PATH, useValue: "/food" },
        { provide: MatSnackBar, useValue: snack },
        FoodNavigation,
      ],
    });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => controller.verify());

  it("recognises the food API by its address", () => {
    expect(isFoodApiRequest(API)).toBe(true);
    expect(isFoodApiRequest(OTHER)).toBe(false);
    expect(isFoodApiRequest("/assets/i18n/en.json")).toBe(false);
  });

  it("sends the portal's token to the food API", () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, "portal-token");

    http.get(API).subscribe();

    const request = controller.expectOne(API);
    expect(request.request.headers.get("Authorization")).toBe("Bearer portal-token");
    request.flush({});
  });

  it("reads the token on every call, so a renewal or sign-out in the host is seen at once", () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, "first");
    http.get(API).subscribe();
    controller.expectOne(API).flush({});

    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, "second");
    http.get(API).subscribe();
    const renewed = controller.expectOne(API);
    expect(renewed.request.headers.get("Authorization")).toBe("Bearer second");
    renewed.flush({});

    localStorage.removeItem(HOST_ACCESS_TOKEN_KEY);
    http.get(API).subscribe();
    const signedOut = controller.expectOne(API);
    expect(signedOut.request.headers.has("Authorization")).toBe(false);
    signedOut.flush({});
  });

  it("sends no header when there is no portal token", () => {
    http.get(API).subscribe();

    const request = controller.expectOne(API);
    expect(request.request.headers.has("Authorization")).toBe(false);
    request.flush({});
  });

  it("never sends the token to any other address", () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, "portal-token");

    http.get(OTHER).subscribe();

    const request = controller.expectOne(OTHER);
    expect(request.request.headers.has("Authorization")).toBe(false);
    request.flush({});
  });

  it("keeps an Authorization header the caller already set", () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, "portal-token");

    http.get(API, { headers: { Authorization: "Bearer explicit" } }).subscribe();

    const request = controller.expectOne(API);
    expect(request.request.headers.get("Authorization")).toBe("Bearer explicit");
    request.flush({});
  });

  it("shows the access message on a 401 or 403 from the food API and stays where it is", () => {
    const navigate = vi.spyOn(TestBed.inject(Router), "navigate").mockResolvedValue(true);
    const navigateByUrl = vi.spyOn(TestBed.inject(Router), "navigateByUrl").mockResolvedValue(true);

    for (const status of [401, 403]) {
      http.get(API).subscribe({ error: () => undefined });
      controller.expectOne(API).flush({}, { status, statusText: "Denied" });
    }

    expect(snack.open).toHaveBeenCalledTimes(2);
    expect(snack.open).toHaveBeenCalledWith(FOOD_ACCESS_DENIED_MESSAGE, "Dismiss", { duration: 10000 });
    expect(navigate).not.toHaveBeenCalled();
    expect(navigateByUrl).not.toHaveBeenCalled();
    controller.expectNone((r) => r.url.includes("/auth/"));
  });

  it("shows the server's message, or a rate-limit notice, for other failures of the food API", () => {
    http.get(API).subscribe({ error: () => undefined });
    controller.expectOne(API).flush({ message: "Order not found" }, { status: 404, statusText: "Not Found" });
    http.get(API).subscribe({ error: () => undefined });
    controller.expectOne(API).flush({}, { status: 429, statusText: "Too Many Requests" });
    http.get(API).subscribe({ error: () => undefined });
    controller.expectOne(API).flush("boom", { status: 500, statusText: "Server Error" });

    expect(snack.open).toHaveBeenNthCalledWith(1, "Order not found", "Dismiss", { duration: 5000 });
    expect(snack.open).toHaveBeenNthCalledWith(2, "Too many requests. Please retry shortly.", "Dismiss", { duration: 5000 });
    expect(snack.open).toHaveBeenNthCalledWith(3, "The request could not be completed.", "Dismiss", { duration: 5000 });
  });

  it("leaves a failed call to another address alone: no message, no redirect", () => {
    const navigate = vi.spyOn(TestBed.inject(Router), "navigate").mockResolvedValue(true);
    let failed = 0;
    http.get(OTHER).subscribe({ error: () => failed++ });

    controller.expectOne(OTHER).flush({}, { status: 401, statusText: "Unauthorized" });

    expect(failed).toBe(1);
    expect(snack.open).not.toHaveBeenCalled();
    expect(navigate).not.toHaveBeenCalled();
  });
});

describe("readHostToken", () => {
  afterEach(() => vi.restoreAllMocks());

  it("returns the stored token", () => {
    localStorage.setItem(HOST_ACCESS_TOKEN_KEY, "t");
    expect(readHostToken()).toBe("t");
    localStorage.removeItem(HOST_ACCESS_TOKEN_KEY);
    expect(readHostToken()).toBeNull();
  });

  it("returns null when storage cannot be read", () => {
    vi.spyOn(Storage.prototype, "getItem").mockImplementation(() => {
      throw new Error("blocked");
    });

    expect(readHostToken()).toBeNull();
  });
});
