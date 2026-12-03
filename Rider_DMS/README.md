# Rider DMS (Document Management System)

Copied into `bestride-rider-app` from `2026_RailCab_DMS` (untouched, no README existed there —
see `docs/production-operations.md` for the original ops notes this copy inherited).

Port (9004) and context-path (`/api/v1`) already match `Rider_ApiGateway`'s existing
`/api/dms/**` route exactly, so no config drift to fix here.

Handles document upload/storage/retention (soft-delete purge, legal-hold/retention checks) —
this is the natural home for driver KYC document uploads (`driver_documents` table), which the
Rider App MVP's 5 extracted microservices (Pricing/Location/Dispatch/Ride/Payment) explicitly
left unowned. Wiring Rider_DispatchService's driver-onboarding flow to call this service instead
of leaving `driver_documents` stranded in the monolith is a natural next step.

`railcab.time.legacy-zone` (env `RAILCAB_TIME_LEGACY_ZONE`, IANA id, default `Asia/Kolkata`): the zone in which this service wrote its zone-less timestamps; informational for now, a startup log line and the gauge `railcab.time.legacy_zone.mismatch` warn when the JVM zone's offset differs (see docs/TIMEZONE_BACKEND_PLAN.md, Stage A.1).
