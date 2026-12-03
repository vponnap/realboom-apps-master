# Production secrets checklist — matrimonial-api

Every value below currently has a dev-only placeholder baked into `application.properties`
(that's what lets the app boot without any of this configured). `DevPlaceholderSecretsWarner`
logs a loud warning at startup for any of these still in effect - don't ignore that warning
in a real deployment.

Load the real values as environment variables on whatever platform runs this service
(a secrets manager / your deployment platform's env var config), not by editing
`application.properties` directly. `.env.production` in this directory has three of the
six groups below already filled in with generated values - it's gitignored, never commit it.

## 1. Generated for you — ready to use as-is

These are pure random secrets with no external account involved, so they've already been
generated (see `.env.production`) with a cryptographically secure generator:

- **`JWT_SECRET`** — HMAC signing key for access tokens. 48 random bytes, base64.
- **`UAM_JWT_SECRET`** (and the platform `JWT_SECRET`) - the signing secret shared with Rider_UAM. Staff and customer
  sign-in tokens come from UAM, so this API only verifies them. The same value also verifies the service tokens
  Rider_WorkflowService sends to `/api/v1/internal/workflow/**`.
- **`RIDER_INTERNAL_SERVICE_TOKEN`** - shared `X-Rider-Service-Token` for other Rider services calling `/api/v1/internal/**`.

There is no TOTP key and no ops bootstrap secret any more: staff accounts, 2FA and first-admin creation live in
Rider_UAM, not here.

If you want to regenerate any of these yourself instead:
```
openssl rand -base64 48    # JWT_SECRET
openssl rand -base64 32    # RIDER_INTERNAL_SERVICE_TOKEN
```

## 2. Requires a Google Cloud Console project — you must do this

- **`GOOGLE_CLIENT_ID`** / **`GOOGLE_CLIENT_SECRET`** — needed for Google login.
  1. https://console.cloud.google.com/ → create/select a project.
  2. APIs & Services → Credentials → Create Credentials → OAuth client ID → Web application.
  3. Authorized redirect URI: `https://<your-domain>/login/oauth2/code/google`.
  4. Copy the generated client ID and client secret into your env vars.

## 3. Requires a Firebase project — you must do this

- **`FCM_CREDENTIALS_PATH`** — path to a service-account JSON for push notifications.
  Without it, `FcmNotificationService` only logs pushes (`[push:dev-mode] ...`), never
  actually sends them - the app runs fine, it just doesn't push.
  1. https://console.firebase.google.com/ → create/select a project.
  2. Project settings → Service accounts → Generate new private key → downloads a JSON file.
  3. Store that file securely on the server and point `FCM_CREDENTIALS_PATH` at it
     (not committed to git, not baked into a container image layer that ends up public).

## 4. Requires a real mail provider — you must do this

- **`SMTP_HOST`**, **`SMTP_PORT`**, **`SMTP_USERNAME`**, **`SMTP_PASSWORD`**,
  **`SMTP_AUTH=true`**, **`SMTP_STARTTLS=true`** — this is the system of record for every
  credential-related email (registration verification, in future: password reset, TOTP
  enrollment confirmation). Any transactional-email provider works (SendGrid, AWS SES,
  Mailgun, Postmark, etc.) - use the SMTP credentials it gives you, not its API.

- **`MAIL_FROM_ADDRESS`** / **`MAIL_FROM_NAME`** — the branded sender the templates go out
  as (see `config/MailBrandingProperties`). `MAIL_FROM_ADDRESS` must be an address your
  provider is verified to send as, on a domain with SPF/DKIM set up for it - a mismatch here
  is the single most common cause of transactional mail landing in spam.
- **`MAIL_LOGO_URL`** — optional. Left blank, the email templates draw the pasupu/kumkuma
  emblem in HTML, which needs no hosting and survives image blocking. Set it to a hosted
  PNG (~240x240, **never** an SVG - Gmail strips those) once the real logo is published, and
  the templates switch to it with no code change.
- **`MAIL_APP_URL`**, **`MAIL_SUPPORT_EMAIL`**, **`MAIL_COMPANY_ADDRESS`**,
  **`MAIL_PRIVACY_URL`**, **`MAIL_TERMS_URL`**, **`MAIL_PREFERENCES_URL`** — the
  call-to-action target and the footer identity block. The postal address and a working
  preferences link are not decoration: bulk senders are expected to carry them, and
  Gmail/Outlook reputation scoring notices when they are missing.
- **`THYMELEAF_CACHE`** — leave at `true` in production; set `false` only while iterating on
  the markup in `src/main/resources/templates/email/`.

## 5. Requires real production databases — you must do this

- **`MONGODB_URI`** (if running the `mongo` profile) or **`MYSQL_URL`** /
  **`MYSQL_USERNAME`** / **`MYSQL_PASSWORD`** (if running `mysql`) - point at your actual
  managed database instance, not the local dev Docker containers
  (`matrimonial-mongodb`/`matrimonial-mysql`) referenced elsewhere in this repo's notes.
- If using MySQL: Flyway migrations (`src/main/resources/db/migration/`) run automatically
  on startup against whatever `MYSQL_URL` points to - make sure that database is reachable
  and the credentials have DDL permission before first deploy.

## 6. Review before going live (currently point at localhost/dev values)

- **`VERIFICATION_BASE_URL`** — must be your real public API URL
  (`https://api.yourdomain.com/api/auth/verify`), not `http://localhost:8080/...`, or
  verification links in emails will be dead links for real users.
- **`OAUTH2_SUCCESS_REDIRECT_URL`** / **`OAUTH2_FAILURE_REDIRECT_URL`** — the Flutter app's
  custom URL scheme (default `pasupukunkuma://oauth2/...`); only needs changing if that
  scheme itself ever changes, not for a web deployment.
- **`OAUTH2_WEB_SUCCESS_REDIRECT_URL`** / **`OAUTH2_WEB_FAILURE_REDIRECT_URL`** — used instead
  of the two above whenever Google Login was started with `?client=web` (matrimonial-web-ops's
  "Continue with Google" button does this). Must point at your real deployed ops-portal origin
  + `/auth/google-callback`, not `http://localhost:4200/...`.

- **`CORS_ALLOWED_ORIGIN_PATTERNS`** — comma-separated browser origins allowed to call this
  API (`*` wildcards supported). Unset means the code default: any `localhost`/`127.0.0.1`
  port. A deployed API that sets this to production origins only will CORS-block every
  local dev frontend pointed at it (`Access-Control-Allow-Origin` missing on the preflight),
  so include `http://localhost:*` alongside the real origins if that's a workflow you want.

## One-time data fix before deploying the Mongo unique-index change

`spring.data.mongodb.auto-index-creation` is now `true` (see `application-mongo.properties`).
Spring Data MongoDB has not created `@Indexed` indexes automatically since 3.0, so
`UserDocument.email`'s `@Indexed(unique = true)` was declared but never enforced — two
racing registrations could create two users with the same address, after which every
login for it fails with `IncorrectResultSizeDataAccessException: ... returned non unique
result` (a 500). MySQL was never affected: its baseline schema already has
`UNIQUE KEY (email)` on `users`.

**Startup will fail if the collection still contains duplicates when the index is built**,
so de-duplicate first. Find them:

```js
db.users.aggregate([
  { $group: { _id: "$email", n: { $sum: 1 }, ids: { $push: "$_id" } } },
  { $match: { n: { $gt: 1 } } }
])
```

Then, for each group, keep the row the member actually uses (normally the oldest
`createdAt`, or whichever has `googleId`/a real `passwordHash` and their profile data)
and delete the rest by `_id`. Verify the aggregate returns nothing before redeploying.

## Not covered here (infrastructure, not secrets)

HTTPS/TLS termination, rate-limit tuning beyond the defaults in `application.properties`
(`app.ratelimit.*`), monitoring/alerting, and database backups are real pre-launch needs
too, but they're operational setup rather than a secret value to configure - see
`matrimonial-api/CLAUDE.md`'s Notes/gotchas for what's already been decided in code.
