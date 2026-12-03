/**
 * Centralizes every REST path this app calls, grouped by the microservice/module that owns it,
 * mirroring the pattern already used by Rider_CustomerApp/Rider_DriverApp's lib/core/api/
 * api_endpoints.dart. Each service's *base* URL (host + version, where the version is already
 * fixed since this app calls each backend directly rather than through Rider_ApiGateway) lives
 * in environment.ts/environment.development.ts -- that's the part that changes per environment.
 * The path segment below is what's appended to that base.
 *
 * This file is documentation-first: it records every endpoint this app is CURRENTLY calling (as
 * of this audit), so a future version bump or path change has one place to look, rather than a
 * grep across ~35 component/service files. It does not itself change any runtime behavior --
 * existing services still build their own request URLs; migrating them to import from here is a
 * separate, larger follow-up if wanted.
 *
 * Two known mismatches are flagged inline below rather than "fixed" by guessing at intent -- see
 * each class's own doc comment.
 */

/** AdminUserService / admin-users.ts / admin-user-dialog.ts (environment.apiUrl) — admin-panel
 *  user account management (AdminUserController). */
export class AdminUsersEndpoints {
  static list() { return '/admin/admin-users'; }
  static create() { return '/admin/admin-users'; }
  static update(id: string) { return `/admin/admin-users/${id}`; }
  static toggleStatus(id: string) { return `/admin/admin-users/${id}/toggle-status`; }
  static delete(id: string) { return `/admin/admin-users/${id}`; }
}

/** analytics.ts (environment.apiUrl) — AnalyticsController. */
export class AnalyticsEndpoints {
  static summary() { return '/admin/analytics/summary'; }
  static revenue() { return '/admin/analytics/revenue'; }
  static rides() { return '/admin/analytics/rides'; }
  static drivers() { return '/admin/analytics/drivers'; }
  static vendors() { return '/admin/analytics/vendors'; }
  static zones() { return '/admin/analytics/zones'; }
  static customers() { return '/admin/analytics/customers'; }
  static export() { return '/admin/analytics/export'; }
}

/** dashboard.ts (environment.apiUrl) — DashboardController. */
export class DashboardEndpoints {
  static summary() { return '/admin/dashboard/summary'; }
}

/** driver-onboarding.ts (environment.apiUrl) — DriverController's onboarding sub-flow. */
export class DriverOnboardingEndpoints {
  static sendOtp() { return '/admin/drivers/onboarding/send-otp'; }
  static verifyOtp() { return '/admin/drivers/onboarding/verify-otp'; }
  static status() { return '/admin/drivers/onboarding/status'; }
  static register() { return '/admin/drivers/onboarding/register'; }
}

/** drivers.ts (environment.apiUrl) — DriverController's approval/lifecycle management. */
export class DriversEndpoints {
  static pending() { return '/admin/drivers/pending'; }
  static list() { return '/admin/drivers'; }
  static byId(id: string) { return `/admin/drivers/${id}`; }
  static approve(id: string) { return `/admin/drivers/${id}/approve`; }
  static reject(id: string) { return `/admin/drivers/${id}/reject`; }
  static suspend(id: string) { return `/admin/drivers/${id}/suspend`; }
  static reactivate(id: string) { return `/admin/drivers/${id}/reactivate`; }
  static bgvClear(id: string) { return `/admin/drivers/${id}/bgv-clear`; }
}

/** fare-engine.ts (environment.apiUrl) — FareController + SurgeController. Geo zones are not here:
 *  they are served by Rider_PricingService (see GeoZoneService). */
export class FareEndpoints {
  static config() { return '/admin/fare/config'; }
  static calculate() { return '/admin/fare/calculate'; }
}
export class SurgeEndpoints {
  static history() { return '/admin/surge/history'; }
  static zones() { return '/admin/surge/zones'; }
  static override(zoneId: string) { return `/admin/surge/zones/${zoneId}/override`; }
}

/** finance.ts (environment.apiUrl) — FinanceController. */
export class FinanceEndpoints {
  static overview() { return '/admin/finance/overview'; }
  static gstReport() { return '/admin/gst-report'; }
  static payoutsInitiate() { return '/admin/payouts/initiate'; }
  static payouts() { return '/admin/payouts'; }
  static payout(id: string) { return `/admin/payouts/${id}`; }
  static invoicesGenerate() { return '/admin/invoices/generate'; }
  static invoices() { return '/admin/invoices'; }
  static invoice(id: string) { return `/admin/invoices/${id}`; }
  static invoicePdf(id: string) { return `/admin/invoices/${id}/pdf`; }
  static earnings(entityType: string, entityId: string) { return `/admin/earnings/${entityType}/${entityId}`; }
  static disputes() { return '/admin/disputes'; }
  static disputeResolve(id: string) { return `/admin/disputes/${id}/resolve`; }
}

/** notifications.ts / broadcast-dialog.ts (environment.apiUrl) — NotificationController. */
export class AdminNotificationsEndpoints {
  static list() { return '/admin/notifications'; }
  static send() { return '/admin/notifications/send'; }
  static cancel(id: string) { return `/admin/notifications/${id}/cancel`; }
  static byId(id: string) { return `/admin/notifications/${id}`; }
  static templates() { return '/admin/notifications/templates'; }
}

/** in-app-notification-service.ts (environment.nmsBaseUrl, via the gateway) — Rider_NMS's
 *  InAppNotificationController. */
export class InAppNotificationEndpoints {
  static list() { return '/in-app/notifications'; }
  static unreadCount() { return '/in-app/notifications/unread-count'; }
  static markRead(id: string) { return `/in-app/notifications/${id}/read`; }
  static markAllRead() { return '/in-app/notifications/read-all'; }
}

/** fleet.ts / vehicle-*-dialog.ts (environment.apiUrl) — VehicleController. */
export class VehiclesEndpoints {
  static list() { return '/admin/vehicles'; }
  static create() { return '/admin/vehicles'; }
  static byId(id: string) { return `/admin/vehicles/${id}`; }
  static maintenanceAlerts() { return '/admin/vehicles/maintenance-alerts'; }
  static verify(id: string) { return `/admin/vehicles/${id}/verify`; }
  static activate(id: string) { return `/admin/vehicles/${id}/activate`; }
  static deactivate(id: string) { return `/admin/vehicles/${id}/deactivate`; }
  static updateLocation(id: string) { return `/admin/vehicles/${id}/update-location`; }
}

/** vendors.ts / vendor-detail-dialog.ts (environment.apiUrl) — VendorController (admin-side). */
export class VendorsEndpoints {
  static pendingApproval() { return '/admin/vendors/pending-approval'; }
  static list() { return '/admin/vendors'; }
  static approve(id: string) { return `/admin/vendors/${id}/approve`; }
  static reject(id: string) { return `/admin/vendors/${id}/reject`; }
  static suspend(id: string) { return `/admin/vendors/${id}/suspend`; }
}

/** vendor-register.ts / vendor-documents.ts (environment.apiUrl, already "/api/v1" -- this app
 *  calls AdminAPI directly, not through the gateway, so apiUrl's own "/v1" already covers these;
 *  no "admin" segment, since PublicVendorController's own mapping is bare "/vendors") —
 *  PublicVendorController. */
export class PublicVendorEndpoints {
  static register() { return '/vendors/register'; }
}

/** support.ts / ticket-detail-dialog.ts (environment.apiUrl) — SupportController (admin-side)
 *  and AdminSupportReviewController. */
export class SupportEndpoints {
  static tickets() { return '/admin/support/tickets'; }
  static ticket(id: string) { return `/admin/support/tickets/${id}`; }
  static slaReport() { return '/admin/support/tickets/sla-report'; }
  static resolve(id: string) { return `/admin/support/tickets/${id}/resolve`; }
  static escalate(id: string) { return `/admin/support/tickets/${id}/escalate`; }
  static assign(id: string) { return `/admin/support/tickets/${id}/assign`; }
  static messages(id: string) { return `/admin/support/tickets/${id}/messages`; }
  static refundsInitiate() { return '/admin/support/refunds/initiate'; }
}

/** rides.ts / ride-detail-dialog.ts / scheduled-cabs.component.ts (environment.apiUrl) —
 *  RideController (admin-side oversight). */
export class AdminRidesEndpoints {
  static list() { return '/admin/rides'; }
  static byId(id: string) { return `/admin/rides/${id}`; }
  static forceComplete(id: string) { return `/admin/rides/${id}/force-complete`; }
  static reassign(id: string) { return `/admin/rides/${id}/reassign`; }
  static cancel(id: string) { return `/admin/rides/${id}/cancel`; }
}

/** settings.ts (environment.apiUrl) — SettingsController. */
export class SettingsEndpoints {
  static config() { return '/admin/config'; }
}

/** auth-service.ts / change-password.ts / forgot-password.ts / settings.ts / profile.ts
 *  (environment.apiUrl) — AuthController. NOTE: forgot-password/reset-password and the
 *  sessions/{id} family below were found in this audit but weren't in this project's earlier
 *  AuthController scan -- unverified against current backend source, flagged for confirmation
 *  rather than assumed correct. */
export class AdminAuthEndpoints {
  static login() { return '/auth/login'; }
  static changePassword() { return '/v1/uam/identity/account/change-password'; }
  static setupTotp() { return '/auth/setup-totp'; }
  static verifyTotp() { return '/auth/verify-totp'; }
  static disableTotp() { return '/auth/disable-totp'; }
  static logout() { return '/auth/logout'; }
  static profile() { return '/auth/profile'; }
  /** Unverified against AuthController's current source -- see class doc comment. */
  static forgotPassword() { return '/auth/forgot-password'; }
  /** Unverified against AuthController's current source -- see class doc comment. */
  static resetPassword() { return '/auth/reset-password'; }
  /** Unverified against AuthController's current source -- see class doc comment. */
  static sessions() { return '/auth/sessions'; }
  /** Unverified against AuthController's current source -- see class doc comment. */
  static session(id: string) { return `/auth/sessions/${id}`; }
  /** Unverified against AuthController's current source -- see class doc comment. */
  static revokeOtherSessions() { return '/auth/sessions/revoke-others'; }
}

/** train-bookings.ts (environment.bookingApiUrl, "/booking" suffix stripped, via the
 *  gateway to Rider_BookingsAPI) — IrctcController (admin-side). */
export class TrainBookingsEndpoints {
  static adminBookings() { return '/irctc/booking/admin/bookings'; }
}

/** station-queue.component.ts (environment.bookingApiUrl, "/booking" suffix stripped) —
 *  StationController. */
export class StationEndpoints {
  static list() { return '/station/list'; }
  static create() { return '/station'; }
  static update(stationCode: string) { return `/station/${stationCode}`; }
  static delete(stationCode: string) { return `/station/${stationCode}`; }
  static queueLeave(stationCode: string) { return `/station/${stationCode}/queue/leave`; }
}

/**
 * payment.service.ts (environment.paymentApiUrl, via the gateway to Rider_AdminAPI) —
 * PaymentController's real endpoints only cover 3 of these 7 methods.
 *
 * KNOWN MISMATCH (flagged, not fixed): getTransaction() (/inq, GET+query-param),
 * getStateTransitions() (/transitions/{id}), refund() (/refund), and settle() (/settlement) call
 * paths that do not exist on AdminAPI's PaymentController, which only has create-payment,
 * check-status (POST+body), submit, getall, and dashboard/summary. The richer PaymentTransaction
 * model this file uses (settlement fields, refund fields, RRN, auth codes) suggests it was
 * written against a different/richer backend contract than exists today. This needs a product
 * decision (build the missing endpoints, or remove these frontend methods), not a path rename.
 */
export class PaymentEndpoints {
  static dashboardSummary() { return '/dashboard/summary'; }
  static getAll() { return '/getall'; }
  static createPayment() { return '/create-payment'; }
  static checkStatus() { return '/check-status'; }
  /** MISMATCH -- see class doc comment. Real backend has no GET-by-id; closest is check-status. */
  static inquiry() { return '/inq'; }
  /** MISMATCH -- see class doc comment. No backend equivalent found. */
  static stateTransitions(paymentId: string) { return `/transitions/${paymentId}`; }
  /** MISMATCH -- see class doc comment. No backend equivalent found. */
  static refund() { return '/refund'; }
  /** MISMATCH -- see class doc comment. No backend equivalent found. */
  static settlement() { return '/settlement'; }
}

/**
 * fcm-service.ts (environment.nmsBaseUrl, via the gateway to Rider_NMS) — DeviceTokenController.
 * Fixed this session: nmsBaseUrl previously didn't exist in this app's environment.ts at all;
 * this endpoint was incorrectly derived from apiUrl (AdminAPI's own base), which doesn't serve it.
 */
export class NmsDeviceEndpoints {
  static fcmToken() { return '/devices/fcm-token'; }
}
