# Matrimony privilege catalog proposal

Status: proposal for owner review. The entries below are already added to `privilege.json` in **both**
`Rider_ApiGateway/src/main/resources` and `Rider_UAM/src/main/resources` (byte-identical, ids 737 to 803),
but they are granted to **no role except SUPER_ADMIN**. Confirm them, then grant them (see "Roles that need grants").

Scope: every staff surface of `matrimonial-api`, i.e. every mapping under `/api/v1/matrimony/ops/**` except the
bootstrap endpoint. Customer, agent, public and WebSocket paths stay uncatalogued (authenticated-only at the gateway).

Matching notes (from `PrivilegeBasedAccessFilter`): `apipath` is matched in backend form, which for this service is the
literal client path; `{x}` is a single-segment wildcard; a catalogued path with no entry for the request method is let
through unprotected, so every `/ops` path has an entry for each of its methods (the test
`OpsPrivilegeCatalogTest` fails if one is missing). All entries use `"service": "matrimony"`; there are no wildcard
MANAGE entries, so no self-service endpoint can be swept up by one.

## New entries (67)

| Id | Name | Method | Path | Operation | Who may call it today |
|---|---|---|---|---|---|
| 737 | `MATRIMONY_SETTINGS_READ` | GET | `/api/v1/matrimony/ops/settings` | READ | OPS role (`hasRole('OPS')`) |
| 738 | `MATRIMONY_SETTINGS_MATCHING_WEIGHTS_UPDATE` | PUT | `/api/v1/matrimony/ops/settings/matching-weights` | UPDATE | OPS role (`hasRole('OPS')`) |
| 739 | `MATRIMONY_SETTINGS_INTEREST_UPDATE` | PUT | `/api/v1/matrimony/ops/settings/interest` | UPDATE | OPS role (`hasRole('OPS')`) |
| 740 | `MATRIMONY_SETTINGS_BOOST_UPDATE` | PUT | `/api/v1/matrimony/ops/settings/boost` | UPDATE | OPS role (`hasRole('OPS')`) |
| 741 | `MATRIMONY_SETTINGS_RATE_LIMITS_UPDATE` | PUT | `/api/v1/matrimony/ops/settings/rate-limits` | UPDATE | OPS role (`hasRole('OPS')`) |
| 742 | `MATRIMONY_SETTINGS_PAYMENT_GATEWAY_UPDATE` | PUT | `/api/v1/matrimony/ops/settings/payment-gateway` | UPDATE | OPS role (`hasRole('OPS')`) |
| 743 | `MATRIMONY_SETTINGS_ONBOARDING_FEE_UPDATE` | PUT | `/api/v1/matrimony/ops/settings/onboarding-fee` | UPDATE | OPS role (`hasRole('OPS')`) |
| 744 | `MATRIMONY_SETTINGS_PROFILE_MODERATION_UPDATE` | PUT | `/api/v1/matrimony/ops/settings/profile-moderation` | UPDATE | OPS role (`hasRole('OPS')`) |
| 745 | `MATRIMONY_SETTINGS_ACCOUNT_LIMITS_UPDATE` | PUT | `/api/v1/matrimony/ops/settings/account-limits` | UPDATE | OPS role (`hasRole('OPS')`) |
| 746 | `MATRIMONY_SECURITY_POLICY_READ` | GET | `/api/v1/matrimony/ops/security-policy` | READ | OPS role (`hasRole('OPS')`) |
| 747 | `MATRIMONY_SECURITY_POLICY_UPDATE` | PUT | `/api/v1/matrimony/ops/security-policy` | UPDATE | OPS role (`hasRole('OPS')`) |
| 748 | `MATRIMONY_CONFIG_OPTION_LIST` | GET | `/api/v1/matrimony/ops/config/options` | LIST | OPS role (`hasRole('OPS')`) |
| 749 | `MATRIMONY_CONFIG_OPTION_CREATE` | POST | `/api/v1/matrimony/ops/config/options` | CREATE | OPS role (`hasRole('OPS')`) |
| 750 | `MATRIMONY_CONFIG_OPTION_ACTIVATE` | POST | `/api/v1/matrimony/ops/config/options/{id}/activate` | CREATE | OPS role (`hasRole('OPS')`) |
| 751 | `MATRIMONY_CONFIG_OPTION_DEACTIVATE` | POST | `/api/v1/matrimony/ops/config/options/{id}/deactivate` | CREATE | OPS role (`hasRole('OPS')`) |
| 752 | `MATRIMONY_AGENT_CREATE` | POST | `/api/v1/matrimony/ops/agents` | CREATE | OPS role (`hasRole('OPS')`) |
| 753 | `MATRIMONY_AGENT_LIST` | GET | `/api/v1/matrimony/ops/agents` | LIST | OPS role (`hasRole('OPS')`) |
| 754 | `MATRIMONY_OPS_USER_CREATE` | POST | `/api/v1/matrimony/ops/users` | CREATE | OPS role (`hasRole('OPS')`) |
| 755 | `MATRIMONY_OPS_USER_LIST` | GET | `/api/v1/matrimony/ops/users` | LIST | OPS role (`hasRole('OPS')`) |
| 756 | `MATRIMONY_OPS_USER_DEACTIVATE` | POST | `/api/v1/matrimony/ops/users/{userId}/deactivate` | CREATE | OPS role (`hasRole('OPS')`) |
| 757 | `MATRIMONY_CUSTOMER_PENDING_ACTIVATION_LIST` | GET | `/api/v1/matrimony/ops/customers/pending-activation` | LIST | OPS role (`hasRole('OPS')`) |
| 758 | `MATRIMONY_CUSTOMER_ACTIVATE` | POST | `/api/v1/matrimony/ops/customers/{userId}/activate` | CREATE | OPS role (`hasRole('OPS')`) |
| 759 | `MATRIMONY_CUSTOMER_CREDITS_GRANT` | POST | `/api/v1/matrimony/ops/customers/{userId}/credits` | CREATE | OPS role (`hasRole('OPS')`) |
| 760 | `MATRIMONY_PROFILE_REVIEW_QUEUE_LIST` | GET | `/api/v1/matrimony/ops/profiles/review-queue` | LIST | OPS role (`hasRole('OPS')`) |
| 761 | `MATRIMONY_PROFILE_SEARCH` | GET | `/api/v1/matrimony/ops/profiles/search` | LIST | OPS role (`hasRole('OPS')`) |
| 762 | `MATRIMONY_PROFILE_READ` | GET | `/api/v1/matrimony/ops/profiles/{profileId}` | READ | OPS role (`hasRole('OPS')`) |
| 763 | `MATRIMONY_PROFILE_APPROVE` | POST | `/api/v1/matrimony/ops/profiles/{profileId}/approve` | CREATE | OPS role (`hasRole('OPS')`) |
| 764 | `MATRIMONY_PROFILE_REJECT` | POST | `/api/v1/matrimony/ops/profiles/{profileId}/reject` | CREATE | OPS role (`hasRole('OPS')`) |
| 765 | `MATRIMONY_PROFILE_RM_ASSIGNMENT_UPDATE` | PUT | `/api/v1/matrimony/ops/profiles/{profileId}/rm-assignment` | UPDATE | OPS role (`hasRole('OPS')`) |
| 766 | `MATRIMONY_PROFILE_RM_ASSIGNMENT_READ` | GET | `/api/v1/matrimony/ops/profiles/{profileId}/rm-assignment` | READ | OPS role (`hasRole('OPS')`) |
| 767 | `MATRIMONY_RM_ASSIGNMENT_MINE_LIST` | GET | `/api/v1/matrimony/ops/rm-assignments/mine` | LIST | OPS role (`hasRole('OPS')`) |
| 768 | `MATRIMONY_PROFILE_RM_NOTE_CREATE` | POST | `/api/v1/matrimony/ops/profiles/{profileId}/rm-notes` | CREATE | OPS role (`hasRole('OPS')`) |
| 769 | `MATRIMONY_PROFILE_RM_NOTE_LIST` | GET | `/api/v1/matrimony/ops/profiles/{profileId}/rm-notes` | LIST | OPS role (`hasRole('OPS')`) |
| 770 | `MATRIMONY_MATCH_DIGEST_SEND` | POST | `/api/v1/matrimony/ops/matchmaking/digests/send` | CREATE | OPS role (`hasRole('OPS')`) |
| 771 | `MATRIMONY_PHOTO_VERIFICATION_QUEUE_LIST` | GET | `/api/v1/matrimony/ops/photos/verification-queue` | LIST | OPS role (`hasRole('OPS')`) |
| 772 | `MATRIMONY_PHOTO_READ` | GET | `/api/v1/matrimony/ops/photos/{photoId}` | READ | OPS role (`hasRole('OPS')`) |
| 773 | `MATRIMONY_PHOTO_VERIFY` | POST | `/api/v1/matrimony/ops/photos/{photoId}/verify` | CREATE | OPS role (`hasRole('OPS')`) |
| 774 | `MATRIMONY_PHOTO_REJECT` | POST | `/api/v1/matrimony/ops/photos/{photoId}/reject` | CREATE | OPS role (`hasRole('OPS')`) |
| 775 | `MATRIMONY_REPORT_LIST` | GET | `/api/v1/matrimony/ops/reports` | LIST | OPS role (`hasRole('OPS')`) |
| 776 | `MATRIMONY_REPORT_DISMISS` | POST | `/api/v1/matrimony/ops/reports/{reportId}/dismiss` | CREATE | OPS role (`hasRole('OPS')`) |
| 777 | `MATRIMONY_REPORT_ACTION` | POST | `/api/v1/matrimony/ops/reports/{reportId}/action` | CREATE | OPS role (`hasRole('OPS')`) |
| 778 | `MATRIMONY_BLOCK_LIST` | GET | `/api/v1/matrimony/ops/blocks` | LIST | OPS role (`hasRole('OPS')`) |
| 779 | `MATRIMONY_SUCCESS_STORY_REVIEW_QUEUE_LIST` | GET | `/api/v1/matrimony/ops/success-stories/review-queue` | LIST | OPS role (`hasRole('OPS')`) |
| 780 | `MATRIMONY_SUCCESS_STORY_APPROVE` | POST | `/api/v1/matrimony/ops/success-stories/{storyId}/approve` | CREATE | OPS role (`hasRole('OPS')`) |
| 781 | `MATRIMONY_SUCCESS_STORY_REJECT` | POST | `/api/v1/matrimony/ops/success-stories/{storyId}/reject` | CREATE | OPS role (`hasRole('OPS')`) |
| 782 | `MATRIMONY_PAYMENT_LIST` | GET | `/api/v1/matrimony/ops/payments` | LIST | OPS role (`hasRole('OPS')`) |
| 783 | `MATRIMONY_PAYMENT_PROFILE_LIST` | GET | `/api/v1/matrimony/ops/payments/profile/{profileId}` | LIST | OPS role (`hasRole('OPS')`) |
| 784 | `MATRIMONY_PAYMENT_READ` | GET | `/api/v1/matrimony/ops/payments/{transactionId}` | READ | OPS role (`hasRole('OPS')`) |
| 785 | `MATRIMONY_PAYMENT_RECHECK` | POST | `/api/v1/matrimony/ops/payments/{transactionId}/recheck` | CREATE | OPS role (`hasRole('OPS')`) |
| 786 | `MATRIMONY_PAYMENT_STATUS_UPDATE` | POST | `/api/v1/matrimony/ops/payments/{transactionId}/status` | CREATE | OPS role (`hasRole('OPS')`) |
| 787 | `MATRIMONY_PAYMENT_REFUND` | POST | `/api/v1/matrimony/ops/payments/{transactionId}/refund` | CREATE | OPS role (`hasRole('OPS')`) |
| 788 | `MATRIMONY_CREDIT_PACK_LIST` | GET | `/api/v1/matrimony/ops/credit-packs` | LIST | OPS role (`hasRole('OPS')`) |
| 789 | `MATRIMONY_CREDIT_PACK_CREATE` | POST | `/api/v1/matrimony/ops/credit-packs` | CREATE | OPS role (`hasRole('OPS')`) |
| 790 | `MATRIMONY_CREDIT_PACK_DEACTIVATE` | POST | `/api/v1/matrimony/ops/credit-packs/{id}/deactivate` | CREATE | OPS role (`hasRole('OPS')`) |
| 791 | `MATRIMONY_SUBSCRIPTION_PLAN_LIST` | GET | `/api/v1/matrimony/ops/subscription-plans` | LIST | OPS role (`hasRole('OPS')`) |
| 792 | `MATRIMONY_SUBSCRIPTION_PLAN_CREATE` | POST | `/api/v1/matrimony/ops/subscription-plans` | CREATE | OPS role (`hasRole('OPS')`) |
| 793 | `MATRIMONY_SUBSCRIPTION_PLAN_DEACTIVATE` | POST | `/api/v1/matrimony/ops/subscription-plans/{id}/deactivate` | CREATE | OPS role (`hasRole('OPS')`) |
| 794 | `MATRIMONY_ANALYTICS_SUMMARY_READ` | GET | `/api/v1/matrimony/ops/analytics/summary` | READ | OPS role (`hasRole('OPS')`) |
| 795 | `MATRIMONY_ANALYTICS_TIMESERIES_READ` | GET | `/api/v1/matrimony/ops/analytics/timeseries` | READ | OPS role (`hasRole('OPS')`) |
| 796 | `MATRIMONY_ANALYTICS_FUNNEL_READ` | GET | `/api/v1/matrimony/ops/analytics/funnel` | READ | OPS role (`hasRole('OPS')`) |
| 797 | `MATRIMONY_ANALYTICS_OPS_PERFORMANCE_READ` | GET | `/api/v1/matrimony/ops/analytics/ops-performance` | READ | OPS role (`hasRole('OPS')`) |
| 798 | `MATRIMONY_ANALYTICS_REVENUE_READ` | GET | `/api/v1/matrimony/ops/analytics/revenue` | READ | OPS role (`hasRole('OPS')`) |
| 799 | `MATRIMONY_ANALYTICS_DEMOGRAPHICS_READ` | GET | `/api/v1/matrimony/ops/analytics/demographics` | READ | OPS role (`hasRole('OPS')`) |
| 800 | `MATRIMONY_AUDIT_LOG_LIST` | GET | `/api/v1/matrimony/ops/audit-logs` | LIST | OPS role (`hasRole('OPS')`) |
| 801 | `MATRIMONY_OPS_NOTIFICATION_LIST` | GET | `/api/v1/matrimony/ops/notifications` | LIST | OPS role (`hasRole('OPS')`) |
| 802 | `MATRIMONY_OPS_NOTIFICATION_UNREAD_COUNT_READ` | GET | `/api/v1/matrimony/ops/notifications/unread-count` | READ | OPS role (`hasRole('OPS')`) |
| 803 | `MATRIMONY_OPS_NOTIFICATION_READ_MARK` | POST | `/api/v1/matrimony/ops/notifications/{notificationId}/read` | CREATE | OPS role (`hasRole('OPS')`) |

"Who may call it today" is the existing method-level `@PreAuthorize("hasRole('OPS')")` check, which is kept (see below).
Today that is any account with the `OPS` role in matrimonial-api; after the gateway enforces the catalog, it is any
Rider role holding the privilege.

## Roles that need grants

- `SUPER_ADMIN` holds all of them already (new privileges are granted to nobody else).
- Whichever Rider role the matrimony ops staff sign in with (the role that maps to matrimonial-api's `OPS`) needs
  all 67 entries to keep the ops portal working. Suggested split if you want tiers:
  - Reviewers: profile review queue/search/read/approve/reject, photo verification, reports, blocks, success stories,
    RM assignment and notes, ops notifications, `MATRIMONY_ANALYTICS_*`.
  - Finance: `MATRIMONY_PAYMENT_*`, `MATRIMONY_CREDIT_PACK_*`, `MATRIMONY_SUBSCRIPTION_PLAN_*`,
    `MATRIMONY_CUSTOMER_CREDITS_GRANT`, `MATRIMONY_ANALYTICS_REVENUE_READ`.
  - Administrators: `MATRIMONY_SETTINGS_*`, `MATRIMONY_SECURITY_POLICY_*`, `MATRIMONY_CONFIG_OPTION_*`,
    `MATRIMONY_AGENT_*`, `MATRIMONY_OPS_USER_*`, `MATRIMONY_AUDIT_LOG_LIST`, `MATRIMONY_MATCH_DIGEST_SEND`.
  Until a tier is granted, those staff get 403 from the gateway.

## Deliberately left uncatalogued

All of these stay authenticated-only at the gateway (the service derives the user from the token) or public.

- Public / auth: `POST /auth/register`, `GET /auth/verify`, `POST /auth/verify-email-otp`, `POST /auth/resend-email-otp`,
  `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`, the OAuth2 handshake
  (`/oauth2/authorization/*`, `/login/oauth2/code/*`).
- Authenticated TOTP enrolment: `/auth/totp/enroll`, `/auth/totp/enroll/confirm`, `/auth/totp/disable`.
- `POST /ops/bootstrap`: public by design (shared secret, self-disables once an ops account exists). It sits under
  `/ops` but must not be catalogued, since nobody holds a privilege before the first ops account exists. The test
  names it as the single exception.
- WebSocket: `/ws`, `/ws-raw` (auth happens at the STOMP CONNECT frame). Public at the gateway.
- Own profile and discovery: `/profiles` (create), `/profiles/me`, `/profiles/me/preference`, `/profiles/me/referrals`,
  `/profiles/me/viewers`, `/profiles/{profileId}`, `/profiles/search`, `/profiles/matches` (+ dismiss),
  `/profiles/blocked`, `/profiles/{profileId}/block`, `/profiles/favorites`, `/profiles/{profileId}/favorite`.
- Photos: `/profiles/me/photos`, `/profiles/me/photos/{photoId}/primary`, `/profiles/me/photos/{photoId}`,
  `/profiles/{profileId}/photos/{photoId}`.
- Interests and matches: `/interests/**`, `/matches/**`.
- Messaging: `/messages/**`, `/conversations/**`.
- Reports and success stories (customer side): `POST /reports`, `/success-stories` (GET, POST), `/success-stories/mine`.
- Payments and credits: `/credit-packs`, `/credits/**`, `/subscription-plans`, `/subscriptions/**`, `/payments/me`,
  `/payments/{transactionId}`, `/profile-boosts/activate`.
- Account: `/account/**` (me, avatar, export, change-password, sessions, phone, language, notification-preferences,
  deactivate, logout-all, delete).
- Customer-readable config: `GET /config/options`, `GET /config/features`.
- Devices: `/notifications/device-tokens` (POST, DELETE).
- Agent self-service: `/agent/me`, `/agent/onboarding-fee`, `/agent/referrals`, `POST /agent/customers`. These are
  the agent's own portal (role `AGENT`), not staff operations. Decision for the owner: leave them as role-checked
  self-service, or add `MATRIMONY_AGENT_*` privileges and a Rider role for agents.
- Service-to-service: `POST /api/v1/internal/profiles` (service token, separate security chain; not a client
  endpoint, so it never gets a privilege).

Two ops paths are really "my own data" for a staff member (`/ops/notifications/**`, `/ops/rm-assignments/mine`).
They are catalogued anyway, because everything under `/ops/**` is staff-only and the test enforces that rule without
exceptions; grant them to every ops role.

## `@PreAuthorize` checks still in place (defense in depth)

Not removed in this step. Remove them once the gateway enforcement has been verified end to end.

- `hasRole('OPS')` on: `OperationalSettingsController`, `OpsAgentController`, `OpsAnalyticsController`,
  `OpsAuditLogController`, `OpsBlockController`, `OpsCreditPackController`, `OpsCustomerActivationController`,
  `OpsMatchDigestController`, `OpsNotificationController`, `OpsPaymentController`, `OpsPhotoVerificationController`,
  `OpsPlatformConfigController`, `OpsProfileReviewController`, `OpsReportController`, `OpsRmController`,
  `OpsSubscriptionPlanController`, `OpsSuccessStoryController`, `SecurityPolicyController` (class level), and
  `OpsUserController` on `POST/GET /ops/users` and `POST /ops/users/{userId}/deactivate` (method level; `/ops/bootstrap`
  has none).
- `hasRole('AGENT')` on `AgentController` (class level).
