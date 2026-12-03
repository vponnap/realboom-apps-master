In the shared Firebase project gateway-2a04c, register an Android app for com.pasupukunkuma.pasupu_kunkuma_matrimony. The app's current google-services.json has no entry for it, so the Android build will likely fail until you do.
Add the SHA-1 and SHA-256 fingerprints for each debug and release key, then download the new google-services.json and copy its app id into firebase_options.dart.
Enable the Google provider in Firebase Authentication.
For iOS, register an iOS app, add GoogleService-Info.plist, and add its reversed client ID as a URL scheme. The placeholders are marked TODO(owner).
Check that UAM's Firebase Admin credentials belong to the same project. Otherwise UAM refuses Google sign-in.







Feature audit. Most of this exists in the matrimony backend from before our work. None of it has been run end to end, and the move to UAM broke a few parts.

Requirement	Status
Mobile and web versions	Mobile: customer app done, but no agent screens in the Flutter app. Web: staff portal loads inside Rider_Web but has not been viewed in a browser. No customer web app.
Admin adds agents/associates	The backend can create agents, but it creates a local account with a password. With UAM sign-in on, that account can't log in. It needs to be created in UAM. "Associate" had no mapping and was treated as a customer, which I've just fixed.
Agents add or refer profiles	Backend has both: add a customer, and refer by code. A referral code entered at onboarding now reaches the backend. Adding a customer also creates a local-only account, so it needs the same UAM fix. The agent and add-customer screens exist in the staff portal but aren't in the Rider_Web navigation, and only super admin and admin may open that section.
Customers onboard themselves	Done through onboarding and the Flutter app, not run end to end.
Pay the team, ops activates; no gateway	Backend has offline payment, activation by ops, and an onboarding fee. The online payment providers are off by default. The Flutter app shows an "activation pending" banner.
Select only after activation, using credits	Backend has the guard and the credits.
Referral credits to agents	Backend credits the agent when ops activates the referred customer.






Here is everything that's left, grouped by state. Nothing below has been run end to end on real services.

**1. Running now (4 agents; none has reported yet)**
- **Ports agent:** moves the Java services to your new listen ports, 9100–9120, with all cross-service references.
- **Matrimony API step 1:** moves its paths to `/api/v1/matrimony/...` and adds `privilege.json` entries for staff endpoints.
- **Flutter app:** adds screen-view reporting to the audit service.
- **Ops portal:** gives every screen a stable audit key and fixes the token refresh for matrimony API calls.

**2. Queued behind the matrimony API agent (they'd clash on the same project)**
- Run the full matrimony tests, which also covers my two fixes made after the last run.
- Gateway: make the matrimony route a plain pass-through, and teach its privilege matching about `matrimony`.
- Update the Flutter and ops-portal paths to the new `/api/v1/matrimony/...`.
- Your removal request, in three pieces: NMS, then DMS, then own auth. Agent and customer creation move to UAM. The shared resilient-client library gets added to matrimony first.
- Matrimony publishes its business actions to the audit service.
- Step 2 of the API conventions: the success and request envelopes, with the clients updated after.

**3. Decisions waiting on you**
- Should UAM refuse unknown Google emails, instead of creating a stray account and then answering "no access"?
- Remove matrimony's own role checks once gateway privileges are proven? I'm keeping them for now.
- NMS language support, and creating agents through UAM. I'll proceed with my proposed defaults unless you say otherwise.
- Frontend ports: "101–105" can't be real ports. Give me the full numbers if you want them applied.
- Confirm the new privilege entries when the table is ready.

**4. Not built yet**
- Customer web app (empty folder).
- Agent screens in the Flutter app.
- Agent and add-customer screens in the Rider_Web navigation, which currently only super admin and admin can open.
- AdminWeb screen to grant and revoke application access.
- Ops portal phase 2: translate about 25 screens into 7 languages, per-button privilege checks, move the notification bell and socket into the host, and restyle screens to the AdminWeb patterns.
- Selfie handoff from onboarding to the profile.
- Payments stay on matrimony's own code, with the online providers off by default.

**5. Your actions outside the code**
- Firebase: register the matrimony Android and iOS apps in `gateway-2a04c`, add SHA fingerprints, files and the URL scheme, and confirm UAM's Firebase credentials match.
- Set `RIDER_INTERNAL_SERVICE_TOKEN` on UAM, onboarding and matrimony.
- Set `UAM_JWT_SECRET` and `MATRIMONY_API_URL`, and register the `MATRIMONY` application in UAM with grants for agents, associates and customers.
- Don't deploy the Rider_Web manifest change before the matrimony remote is deployed.
- Review the AI translations.

**6. Verification gaps**
- Nothing has run on live UAM, onboarding, gateway, NMS, DMS or the databases.
- No browser check of the ops portal or its themes, and no device test of the Flutter app.
- `V6` has never run on real Postgres.
- Old failing tests remain: 21 in the Flutter app, the UAM Flyway test, and the NMS tracing test.

Realistic time: I'd put it at 3–4 weeks of real work, mostly the NMS, DMS and auth removal, plus testing everything together.



















What each profile defaults to

Profile	Username	Email	Password
local	admin	admin@railcab.com	none in the file; it comes from UAM_BOOTSTRAP_ADMIN_PASSWORD, or from Vault as bootstrap-admin-password
default, dev, prod	blank	blank	blank, so no admin is create