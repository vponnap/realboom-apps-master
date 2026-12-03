# Timezone contract (display of dates and times)

Status: phase 0 (inventory and contract) and phase 2 (web display) are done for Rider_Web, Rider_AdminWeb and
realboom-wallet-web. The matrimonial web apps, the Flutter apps and the backend are not touched yet (see
"Phase 1 backend follow-ups").

The platform stores one IANA timezone per user (UAM `users/me`, field `timezone`) and one per organization
(`Tenant.timeZone`). Until now nothing formatted a date with them. This contract says how the web apps do it, with no
change for anyone who has not chosen a timezone.

## 1. Rules

1. Display only. Nothing here changes what is sent to, or stored by, an API.
2. Effective display timezone, first one that is valid wins:
   1. the user's saved timezone;
   2. the organization's timezone, only when the opt-in flag `useOrganizationTimezone` is on (default off);
   3. the browser timezone (`Intl.DateTimeFormat().resolvedOptions().timeZone`);
   4. `Asia/Kolkata`, only when the browser reports nothing.
   An invalid value (not a zone the runtime knows) is ignored and the next one is used.
3. With no user timezone saved and the flag off, the output is exactly what Angular's `DatePipe` prints today in the same
   browser (proved by the parity spec, run under `TZ=Asia/Kolkata`, `America/New_York`, `UTC`, `Europe/London`,
   `Pacific/Kiritimati`, `Pacific/Pago_Pago`, `Australia/Lord_Howe`).
4. Empty or invalid input (`null`, `undefined`, `''`, `NaN`, garbage) gives an empty text and never throws. (`DatePipe`
   throws on garbage strings; that is the one deliberate difference.)

## 2. The three kinds of temporal value

| Kind | Looks like | Meaning | Display |
|---|---|---|---|
| moment | `Date`, epoch number, ISO string with `Z` or an offset (`2026-10-18T10:00:00Z`, `...+05:30`) | a point in time | converted to the effective timezone |
| wall-clock | ISO date-time with no offset (`2026-10-18T10:00:00`, from a backend `LocalDateTime`) | a clock reading in an unknown zone | shown as written, never converted (not treated as UTC) |
| date-only | `YYYY-MM-DD` (also `YYYY-MM`, `YYYY`) | a calendar date (birth date, journey date) | never shifted by any timezone |

Transport: backends send moments mostly as UTC ISO-8601 with `Z`; some send `LocalDateTime` (wall-clock) strings;
date-only fields are `YYYY-MM-DD`. Requests carry the same shapes back, unchanged.

When the effective timezone is the browser's own, the value goes straight to Angular's `formatDate` unchanged, which is
why the output is identical to today. Otherwise a moment is converted by computing the zone's offset for that instant
(`Intl.DateTimeFormat.formatToParts`) and passing the `+hhmm` offset to `formatDate` (Angular 21 does not accept IANA
names); wall-clock and date-only fields are formatted from the fields as written, in UTC, so nothing moves.
Known limit: when the browser itself is in a daylight-saving zone, a converted wall time that falls inside the browser's
own spring-forward gap hour prints one hour later (Angular shifts through the browser's local clock). It is a one-hour
window per year and only for people who chose a timezone different from the browser's.

## 3. Shared code (`Rider-angular-common/projects/rou-shared-lib`, `src/lib/timezone`)

* `RouTimezoneService` (root): `setUserTimezone(tz|null)`, `setOrganizationTimezone(tz|null)`,
  `setUseOrganizationTimezone(bool)`, `reset()`, `effectiveTimezone()` (signal), `effectiveTimezone$`,
  `effectiveTimezoneFor(candidate)`, `isValidTimezone(tz)`, `supportedTimezones()`, `describe(tz?)`,
  `formatDateTime(value, format?, locale?, timezone?)`, `formatLocale(value, 'datetime'|'date'|'time', options?, locale?)`.
  The last user timezone is remembered in `localStorage` (`rou.timezone.user`) only to avoid a flash of the wrong zone on
  reload; the profile load is the source of truth and logout clears it.
* `rou-temporal.helpers.ts`: pure functions (classification, offset, `formatTemporal`, `formatTemporalLocale`,
  `formatDateInZone`, `formatLocaleInZone`) for code that has no service.
* `RouDatePipe` (`| rouDate: format : timezoneOverride? : locale?`, same named formats and patterns as `date`) and
  `<rou-timezone-badge>` ("Asia/Kolkata (UTC+05:30)"), both exported by `RouSharedLibModule`.
* Change detection: the pipe is impure with a one-entry cache (value, format, locale, override, effective timezone).
  A pure pipe is only re-run when its arguments change, so a timezone switch would leave rendered dates stale. Reading
  the timezone signal inside `transform` also marks OnPush views dirty, so they refresh on a switch.
* Federation: `rou-shared-lib` is shared as a singleton by Rider_Web and Rider_AdminWeb (both `remoteEntry.json` list it,
  version 0.0.1, `singleton: true`), so one `RouTimezoneService` serves host and remote. No configuration change needed.
* Guard: each app has `date-display-guard.spec.ts` that fails when a new `| date`, `DatePipe`, `formatDate` import or
  `toLocale*` date formatting appears; exceptions go in `date-display-guard.constants.ts` with a reason.

## 4. Web inventory (before the migration)

Counted over `src/` excluding specs.

| Usage | Rider_Web | Rider_AdminWeb | realboom-wallet-web |
|---|---|---|---|
| `\| date` in templates (files) | 15 (8) | 55 (40) | 33 (18) |
| `DatePipe` | 0 | 0 | 0 |
| `formatDate` from `@angular/common` (files) | 0 | 22 (20) | 0 |
| `toLocale(Date/Time)String` calls | 11 | 15 (3 are number formatting) | 2 |
| `Intl.DateTimeFormat` | 5 (1 `NumberFormat` in invoice, 1 device timezone for push) | 2 (1 zone validity check) | 0 |
| moment / dayjs / date-fns / luxon | 0 | 0 | 0 |
| `new Date(` (logic, API building, display) | 24 | 107 | 20 |

Migrated: Rider_Web 28 sites, Rider_AdminWeb 89, realboom-wallet-web 35. Left on purpose: the invoice sale time in
Rider_Web `payments/payment-invoice` (prints a fixed " IST" suffix, allowlisted), `fcm-service` (sends the device
timezone to the push registry), `cities.service` (validates a zone), `relativeTime` ("5 minutes ago", zone independent),
and every `new Date(` used for logic, request building, comparisons and file names.

### Classification of the fields shown (by model and field name)

* Date-only: `journeyDate`, `periodFrom` / `periodTo` and `weekStartDate` / `weekEndDate` (payouts, invoices),
  `periodEnd` (wallet period close), fleet document expiry and `last_maintenance`, `joiningDate` / `relievingDate`.
* Wall-clock (backend `LocalDateTime`): ride `createdAt` / `scheduledAt`, driver `createdAt` / `lastActiveAt`, payment
  `createdAt` / `updatedAt` / `settledAt`, wallet top-up times, driver payout `requestedAt`, NMS broadcast and
  notification times and attempt logs, `awardedAt`.
* Moment (`Z`): audit `occurredAt`, UAM sessions and login security times, wallet journals `postedAt`, `closedAt`,
  `linkedAt`, workflow `deployedAt` / `at`, train booking timestamps, change-request times.
* Ambiguous, for a human: commission rule `effectiveFrom` / `effectiveTo` (date or instant?); settings `effectiveFrom`;
  `issuedOn` on the invoice; the service-registry times (sent by Eureka as instants but displayed by Rider_Web with
  `date`); the whole AdminAPI payload set (it converts some `LocalDateTime` to `Instant` with the server zone).
  Because a `LocalDateTime` field is shown as written, an ambiguous field that is really an instant sent without `Z`
  is displayed exactly as it is today, never wrongly converted.

### Backend fields that arrive without an offset (seen in the web models)

Rider_RideService `RideResponse.createdAt/scheduledAt`, `ScheduleRideRequest/RescheduleRideRequest.scheduledAt`;
Rider_DispatchService `DriverResponse.lastActiveAt/createdAt/updatedAt`; Rider_PaymentService `PaymentResponse`,
`ReceiptResponse`, `WalletTopupResponse`, `DriverPayoutResponse.requestedAt`, `DriverIncentiveResponse.awardedAt`;
Rider_NMS `NotificationAttemptResponse`, `Broadcast`, `InAppNotification`, `DeviceToken`, `NotificationMessage`,
`NotificationTemplate`; Rider_AdminAPI `BookingRideView` and the `ResponseObject.timestamp`;
Rider_OnboardingService `ResponseObject.timestamp`. Date-only (`LocalDate`): `DriverIncentiveResponse.weekStartDate`,
wallet `PeriodCloseView.periodEnd`, UAM org structure `joinedOn`, matrimonial `dateOfBirth`.

## 5. Phase 1 backend follow-ups (not implemented)

1. Serialize every moment as UTC with `Z` (use `Instant` / `OffsetDateTime`, or have Jackson write `LocalDateTime` fields
   with an explicit zone). Until then those fields stay wall-clock and cannot honour a user timezone.
2. Decide the zone of the server clock behind existing `LocalDateTime` columns and document it.
3. DELIVERED (additive): the login-time timezone. Every sign-in and refresh response (`LoginResponse`, built in one place by
   `LoginSessionService`: password, OTP, Google and refresh, including an organization switch by refresh with
   `X-Organization-Code`) now carries two optional fields: `timezone` (the user's saved IANA zone) and
   `organizationTimeZone` (the zone of the organization the token is issued for, taken from the verified tenant, never
   from request input). Both are null when unset or when the stored value is not a valid IANA id (`IanaTimeZone`).
   No existing field, status or wire format changed; the MFA-challenge response is unchanged. Clients: Rider_Web
   (`AuthService.applySession` calls `setUserTimezone` when the user zone is present, and `setOrganizationTimezone` when
   the field is present, so a switch to an organization without a zone drops the old one; the flag
   `useOrganizationTimezone` stays off), Rider_CustomerApp, Rider_DriverApp and matrimonial-flutter (all three sign in
   through UAM: `SessionTimezone` applies the zone after sign-in and refresh, remembers it in secure storage and re-applies it
   on session restore; absent or null leaves the device zone; logout resets it). Not covered: `GET /users/me` already
   returns the user's `timezone` (the entity field) but has no organization zone; Rider_AdminWeb gets the zone through the
   shared `RouTimezoneService` singleton from Rider_Web; the wallet and matrimonial web apps are not wired.
4. PARTLY DELIVERED: `GET /identity/me/organizations` (`OrganizationView`) now returns `timeZone` (validated, null when unset).
   Still open: store the organization opt-in flag (`useOrganizationTimezone`) with the organization and call
   `setUseOrganizationTimezone` from the web apps.
5. Validate `timezone` on `PUT /users/me` against the IANA list server side (the web picker already restricts it).
6. Mobile apps and the matrimonial web apps: same rules in a later phase.

---

# Flutter inventory and implementation (Rider_CustomerApp, Rider_DriverApp, matrimonial-flutter)

Same rules as the web part, in Dart. Display only; nothing sent to or stored by an API changes.

## F1. Rules as implemented

* Classifier `TemporalValue.classify`: UTC `DateTime`, epoch number, string with `Z`/offset = moment; zone-less string and local
  (non-UTC) `DateTime` = wall-clock, shown as written (a local `DateTime` is what `DateTime.parse` returns for a zone-less string);
  `YYYY`, `YYYY-MM`, `YYYY-MM-DD` = date-only, never shifted; null, empty, garbage = invalid -> the caller's `fallback`, no throw.
* `formatInZone(value, pattern, {locale, fallback, zone})` and `displayDateTime(value)` (the field carrier, for code that needs
  day/month/hour). Patterns are intl patterns or skeletons (`DateFormat.Hm()` == `DateFormat('Hm')`), so each site keeps its pattern and locale.
* `AppTimezone.instance` (`ChangeNotifier`): `setUserTimezone`, `reset`, `effectiveZoneName`, `userZoneName`, `supportedZones`, `isValidZone`.
  Unknown zone is ignored. With no saved zone, or a zone whose offset at that instant equals the device offset, a moment is formatted
  from `toLocal()` through the same `DateFormat`, so output is byte-identical to the old `DateFormat(p).format(x.toLocal())`.
* Known limits: zone-name patterns (`z`, `Z`, `v`) are only right on the device path (none used). The device's IANA name is not
  available in plain Dart (only the abbreviation), so `effectiveZoneName` without a saved zone returns that abbreviation
  (`Asia/Kolkata` only if the device reports nothing); conversions use offsets, not the name. A moment that arrives as an
  already-local `DateTime` (e.g. `DateTime.now()`) counts as wall-clock.
* Code: identical files in each app's `lib/core/timezone/` (`temporal_value.dart`, `app_timezone.dart`, `app_date_time.dart`); the repo has no
  shared Dart package, so they are duplicated (keep the three copies in sync). Dependency added to all three: `timezone`
  (Rider_CustomerApp, Rider_DriverApp `^0.10.1`; matrimonial-flutter `^0.11.2`), already a transitive dependency at the same
  locked version (via flutter_local_notifications). The tz database is loaded lazily, once, inside try/catch, only when a user zone is set.
* Tests per app: `test/core/timezone/app_date_time_test.dart` (parity with intl, Kolkata / New York across DST / Dubai / London / UTC,
  date-only and wall-clock unchanged in 8 zones incl. Kiritimati, Pago_Pago, Lord_Howe, invalid zone, garbage, "zone-less today, Z tomorrow")
  and `date_display_guard_test.dart` + `date_display_guard_allowlist.dart` (fails on a raw `DateFormat` / `.toLocal()` in `lib/` outside `core/timezone`).
* Wiring: logout resets the zone (`auth_provider.dart` in both Rider apps, `auth_session_provider.dart` in matrimonial). UAM sign-in and refresh responses now carry an optional
  `timezone` (see section 5, item 3): `lib/core/timezone/session_timezone.dart` (identical in the three apps) applies it after sign-in
  and refresh, remembers it in secure storage and re-applies it on session restore; absent, null or unknown leaves the device zone.
  No picker was built (no profile screen saves a timezone).

## F2. Inventory (lib/, excluding tests) and migration

Counts of `DateFormat` / `DateTime.parse|tryParse` / `.toLocal()` / `.toUtc()` / manual hour-minute-day formatting before the migration:
Rider_CustomerApp 48 matches in 17 files, Rider_DriverApp about 20 in 12 files, matrimonial-flutter about 45 in 25 files (lib and test). Display sites migrated: Rider_CustomerApp 10,
Rider_DriverApp 7, matrimonial-flutter about 21 (details below).

### Rider_CustomerApp

| File | Kind | Field | Class | Migration |
|---|---|---|---|---|
| wallet_credits/.../credit_transaction_tile.dart | format+toLocal | ledger time | moment or wall-clock | `formatInZone` |
| profile/.../wallet_screen.dart `_date` | format+parse | tx `createdAt` | wall-clock (PaymentService LocalDateTime) | `formatInZone`, fallback = raw text |
| profile/.../edit_profile_screen.dart (2 display) | format | date of birth | date-only | `formatInZone` |
| profile/.../edit_profile_screen.dart:288 | format | DOB sent to API | request building | left (allowlist) |
| cab_booking/services/invoice_service.dart | format+parse | invoice time | wall-clock | `formatInZone`, fallback raw |
| cab_booking/.../confirm_details_screen.dart | format | chosen schedule | device wall-clock | `formatInZone` |
| cab_booking/.../my_trips_screen.dart | format+toLocal | booking createdAt/scheduledAt | wall-clock (RideResponse) | `formatInZone` |
| cab_booking/.../locate_driver_screen.dart | format+toLocal | scheduledTime | wall-clock | `formatInZone` |
| cab_booking/.../chat_screen.dart | hour/minute | message timestamp | moment or wall-clock | `formatInZone(..,'HH:mm')` |
| offers/.../live_offers_screen.dart | parse + d/m/y | offer `validUntil` | ambiguous (date or instant) | `formatInZone(..,'d/M/yyyy')` |
| notifications/notification_inbox_screen.dart | parse+toLocal | "5m ago" label | elapsed time | left (allowlist) |
| core/router/app_router.dart | TimeOfDay | local in-app notification time (`DateTime.now()`) | device-local | left |
| booking_details.dart, map_models.dart, wallet_credits_models.dart, chat_screen.dart (fromJson) | parse | model fields | per field above | left (parsing keeps isUtc) |
| wallet_credits_repository.dart, screen_view_reporter.dart, booking_repository.dart | toUtc / toIso8601String | API request | request building | left |
| onboarding_form_screen.dart | tryParse | picker initial date, value sent as `YYYY-MM-DD` | date-only | left |

### Rider_DriverApp

| File | Kind | Field | Class | Migration |
|---|---|---|---|---|
| trips/.../my_rides_screen.dart | format+toLocal | ride createdAt | wall-clock | `formatInZone` |
| trips/.../chat_screen.dart | format+toLocal | message timestamp | moment or wall-clock | `formatInZone` |
| profile/.../edit_profile_screen.dart | format | date of birth | date-only | `formatInZone` |
| more/.../wallet_screen.dart `_date` | format+parse | payout `requestedAt` | wall-clock | `formatInZone`, fallback raw |
| more/.../wallet_screen.dart (month grouping) | month/year fields | payment createdAt | wall-clock | `displayDateTime` |
| more/.../driver_performance_screen.dart | format | createdAt | wall-clock | `formatInZone` |
| more/.../earnings_screen.dart | d/m/y h:m fields | payment createdAt | wall-clock | `formatInZone(..,'d/M/yyyy  HH:mm')` |
| notifications/notification_inbox_screen.dart | parse+toLocal | "5m ago" label | elapsed time | left (allowlist) |
| more/.../notifications_screen.dart | TimeOfDay | local in-app notification time | device-local | left |
| dashboard_models.dart | tryParse | model fields | wall-clock | left |
| screen_view_reporter.dart, incentive_repository.dart, trip_action_outbox.dart | toUtc / date strings | API request | request building | left |
| onboarding_form_screen.dart | tryParse | picker date | date-only | left |

### matrimonial-flutter

| File | Kind | Field | Class | Migration |
|---|---|---|---|---|
| core/util/relative_time.dart | toLocal + format | any activity time | moment (Z) | `difference` on the value, `displayDateTime` for the day bucket, `formatInZone` |
| notifications/.../notification_inbox_screen.dart | format | local in-app time (`DateTime.now()`) | device-local | `formatInZone` |
| wallet_credits/.../credit_transaction_tile.dart | format+toLocal | ledger time | moment | `formatInZone` |
| monetization/.../subscription_plans_screen.dart | format | `expiresAt` | ambiguous | `formatInZone(..,'yMMMd')` |
| account/services/data_export_pdf_service.dart | format+toLocal | export timestamps | moment | `formatInZone` |
| account/services/data_export_pdf_service.dart:48 | format | PDF file name from `DateTime.now()` | not display | left (allowlist) |
| messaging/presentation (2) | format | `sentAt`, `lastMessageAt` | moment (Instant) | `formatInZone(..,'Hm')` |
| messaging/domain/message_models.dart | parse+toLocal | `_parseTimestamp` | moment | `.toLocal()` removed so the value stays UTC and the facade converts; `DateTime.now()` fallbacks became `.toUtc()` (also `conversation_providers.dart` optimistic message) |
| profile/.../viewers_screen.dart, referrals_screen.dart, blocked_profiles_screen.dart | format | viewedAt / createdAt / blockedAt | wall-clock or moment | `formatInZone` |
| payments/ invoice_pdf_service, payment_result_screen, payment_history_screen (5 sites) | format+toLocal | payment createdAt/updatedAt | wall-clock or moment | `formatInZone` |
| payments/providers/payments_providers.dart `_formatGrantDate` | day/month/year fields | grant `expiresAt` | ambiguous | `displayDateTime` |
| profile/domain/profile.dart `formatApiDate`, wallet_credits_repository, screen_view_reporter | format / toUtc | API request | request building | left |
| profile screens (DOB picker, age calculation), `DateTime.parse` in models | arithmetic / parsing | dateOfBirth etc. | date-only / model | left |

### Ambiguous, for a human

* Offer `validUntil` (Customer), subscription `expiresAt` and grant `expiresAt` (matrimonial): date or instant? Shown as written when zone-less.
* The messaging optimistic message uses `DateTime.now().toUtc()` (a moment); in-app notification times are `DateTime.now()` on the device and stay device-local.
* Customer/Driver chat messages fall back to `DateTime.now()` (local, wall-clock) when the server sends no timestamp.
* Customer scheduled rides are sent as `scheduledAt.toIso8601String()` of a local `DateTime` (zone-less wall-clock) and shown as written.
