# Jenkins credentials the UAT jobs need

Create these in the **UAT** Jenkins (Manage Jenkins > Credentials) before running any UAT job. The values are never stored
in the repository. Develop keeps using the old `realboom_*` ids.

| Credential id | Kind | Used by | What it is |
|---|---|---|---|
| `realboom_uat_postgres_creds` | Username with password | every Postgres-backed service, Observability | PostgreSQL superuser of the production container |
| `realboom_uat_eureka_creds` | Username with password | every Eureka client, ServiceRegistry | Basic-auth login of the service registry |
| `realboom_uat_internal_service_token` | Secret text | all backend services | value of the `X-Rider-Service-Token` header between services |
| `realboom_uat_jwt_secret` | Secret text | gateway and every service that validates JWTs | JWT signing secret (min 256 bit); must be the same in all services |
| `realboom_uat_gateway_forward_key` | Secret text | ApiGateway, UAM, DMS, SearchAPI, MatrimonyAPI, Customer, Onboarding, Dispatch, Admin, ReportService | key the gateway forwards so services trust it |
| `realboom_uat_reports_encryption_key` | Secret text | ReportService | key that protects stored report data (any long random value) |
| `realboom_uat_reports_aes_encryption_key` | Secret text | ReportService | key that protects report files (any long random value) |
| `realboom_uat_reports_legacy_aes_key` | Secret text | ReportService | Base64 AES key of 16, 24 or 32 bytes (`openssl rand -base64 32`) |
| `realboom_uat_internal_jwt_secret` | Secret text | AdminAPI | secret of the internal tokens the admin API exchanges with the services (min 32 characters) |
| `realboom_uat_nms_internal_api_key` | Secret text | NMS, UAM, TrainService | key UAM and TrainService send to NMS |
| `realboom_uat_train_callback_secret` | Secret text | TrainService | callback signature secret |
| `realboom_uat_uam_bootstrap_admin_password` | Secret text | UAM | password of the first super admin (`admin@realboom.com`); change it after the first sign-in |
| `realboom_uat_smtp_credentials` | Username with password | NMS | outbound email account |
| `realboom_uat_razorpay_key_id` | Secret text | PaymentService, TrainService | Razorpay key id (test mode) |
| `realboom_uat_razorpay_key_secret` | Secret text | PaymentService, TrainService | Razorpay key secret (test mode) |
| `realboom_uat_razorpay_webhook_secret` | Secret text | PaymentService | Razorpay webhook secret |
| `realboom_uat_google_maps_web_key` | Secret text | CustomerApp, DriverApp | Google Maps browser key (Maps JavaScript API) baked into the customer and driver web builds as the GOOGLE_MAPS_API_KEY build define. Its HTTP referrer list in Google Cloud must include both sites; without it the apps fall back to OpenStreetMap |
| `realboom_uat_grafana_creds` | Username with password | Observability | Grafana admin login |

Also needed on the Production server, as in Develop: `github-token` (read access to the repository) and the Firebase service-account key at
`/opt/rider/secrets/firebase-service-account.json`.

Use different values from Develop and Production for every secret. The uat JWT secret, gateway key and internal token especially must never be the
shared `...-uat` / `change-in-production` values that the Develop files still contain.

## Build parameters (business values, not credentials)

Set these on the job's "Build with Parameters" page. They are not secrets, so they are plain job parameters, not credentials.

| Job | Parameter | Default | What it is |
|---|---|---|---|
| RideService | `RIDE_SHARE_BASE_URL` | `https://ops.pasupukumkuma.net` | Origin of the public trip-tracking page (Rider_Web `/track`) used in WhatsApp share links when the admin setting `ride.share.baseUrl` is empty. https, no path; an invalid value stops RideService at startup. UAT has no public domain yet: replace this with UAT's own Rider_Web origin when it has one, otherwise links open the production portal. |
| ConfigService | `SUPPORT_PHONE` | empty | Support helpline in E.164 (`+` and country code, digits only), shown as the apps' Call button when `support.phone` is empty. |
| ConfigService | `SUPPORT_WHATSAPP` | empty | Support WhatsApp number in E.164, shown when `support.whatsapp` is empty. |
| ConfigService | `SUPPORT_EMAIL` | empty | Support email address, shown when `support.email` is empty. |

An admin setting always wins over these values. Fill the three support values with the real helpline before go-live, otherwise the
Call / WhatsApp / Email buttons stay hidden; an invalid support value is ignored with a warning in the ConfigService log.
