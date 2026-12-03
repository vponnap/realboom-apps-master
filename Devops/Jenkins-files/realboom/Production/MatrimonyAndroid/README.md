# Matrimony Android (Jenkins job)

# Which one to use: this server is ARM

The production server is **ARM (aarch64)**, and the Android build tool AAPT2 only exists for x86 Linux. On this server the Jenkins job below
fails with `AAPT2 ... Daemon startup failed`, whatever the memory or version settings. So:

- **Build APKs with GitHub Actions** (`.github/workflows/matrimony-android.yml`, setup below). It runs on an x86 runner.
- The **Jenkins job in this folder** is kept for an **x86 Jenkins agent** (for example a small `t3` EC2 instance). Add the agent's label to
  `agent` in the Jenkinsfile if you set one up.

## GitHub Actions: one-time setup

1. **Merge the workflow to `master`.** A manual workflow only appears in the Actions tab once it is on the default branch.
2. **Add the secrets**: repository → *Settings* → *Secrets and variables* → *Actions* → *New repository secret*.

   | Secret | Value |
   |---|---|
   | `ANDROID_KEYSTORE_BASE64` | the release keystore, base64 encoded. PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("matrimony-release.jks"))` (copy the single long line). |
   | `ANDROID_KEY_ALIAS` | the key alias (`pkm`) |
   | `ANDROID_KEYSTORE_PASSWORD` | the keystore password (also the key password) |
   | `AWS_ROLE_ARN` | *(preferred)* ARN of the role GitHub assumes, see below |
   | `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` | *only if you do not use a role*: keys of an IAM user that may write to the bucket prefix |

3. **AWS access for GitHub** (done once by someone with AWS access). Prefer a role, so no long-lived keys exist:
   1. IAM → *Identity providers* → add `token.actions.githubusercontent.com` (audience `sts.amazonaws.com`), if not already there.
   2. IAM → *Roles* → create a role with this trust policy (replace the account id; the repository is `Rajasekhara018/realboom-apps`):
      ```json
      {
        "Version": "2012-10-17",
        "Statement": [{
          "Effect": "Allow",
          "Principal": { "Federated": "arn:aws:iam::<ACCOUNT_ID>:oidc-provider/token.actions.githubusercontent.com" },
          "Action": "sts:AssumeRoleWithWebIdentity",
          "Condition": {
            "StringEquals": { "token.actions.githubusercontent.com:aud": "sts.amazonaws.com" },
            "StringLike": { "token.actions.githubusercontent.com:sub": "repo:Rajasekhara018/realboom-apps:*" }
          }
        }]
      }
      ```
   3. Give the role this permission policy (only the APK folder of the bucket):
      ```json
      {
        "Version": "2012-10-17",
        "Statement": [{
          "Effect": "Allow",
          "Action": ["s3:PutObject", "s3:GetObject"],
          "Resource": "arn:aws:s3:::realboom-prod-dms-documents/app-releases/matrimony-android/*"
        }]
      }
      ```
   4. Put the role's ARN into the secret `AWS_ROLE_ARN`.
4. **Firebase**: `matrimonial-flutter/android/app/google-services.json` must be committed and contain this app's package. After adding the
   release key's SHA-1 / SHA-256 in Firebase, commit the refreshed file so Google sign-in works.

## GitHub Actions: running it

*Actions* tab → **Matrimony Android** → *Run workflow* → choose the branch (normally `master`) → set the version → *Run workflow*.
The result is the same as the Jenkins job: the signed APK as a build artifact (30 days), plus, when `upload_to_s3` is on:
- `s3://<bucket>/<prefix>/<version>-b<run>/matrimony-<version>-b<run>.apk` (+ `.sha256`)
- `s3://<bucket>/<prefix>/latest/matrimony-latest.apk`

The run number is the Android version code, so every build is newer than the last. A link signed through a role works only as long as the
AWS session behind it (about an hour), so prefer the artifact or S3 console for long-lived downloads.

Third-party actions are referenced by version tag. For stricter supply-chain control, pin them to a full commit SHA.

# Jenkins job (needs an x86 agent)


Builds the matrimony Flutter app (`matrimonial-flutter`) as a **signed release APK** and uploads it to S3.

## Create the job once
1. Jenkins → **New Item** → name **Matrimony Android** → *Pipeline*.
2. *Pipeline script from SCM* → Git `https://github.com/Rajasekhara018/realboom-apps.git`, credentials `github-token`,
   branch `master`, script path `Devops/Jenkins-files/realboom/Production/MatrimonyAndroid/Jenkinsfile`.
3. Create the credentials below (Manage Jenkins → Credentials). Nothing secret goes into git. (`android/app/google-services.json` is public
   client configuration, committed with the app, so it is not a credential; the job only checks it is for this app's package.)

| Credentials ID | Kind | Content |
|---|---|---|
| `realboom_matrimony_release_keystore` | Secret file | The release keystore (`.jks`). **Back it up**: without it the published app can never be updated. |
| `realboom_matrimony_release_key_login` | Username with password | Username = key alias, password = keystore *and* key password (use one password for both when creating the key). |
| *(optional)* any ID, given in `AWS_CREDENTIALS_ID` | Username with password | S3 access key id / secret. Leave the parameter blank (the default) to use the server's IAM instance role, as the production DMS does. |

## One-time keystore
```
keytool -genkey -v -keystore matrimony-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias pkm
```
Then add its SHA-1 / SHA-256 to the Android app in the Firebase console (needed for Google sign-in):
`keytool -list -v -keystore matrimony-release.jks -alias pkm`. The job prints the signing certificate's SHA-256 on every build.

## S3: the same settings as the production DMS
The defaults are the DMS's own (see `Production/DMS/Jenkinsfile`): bucket `realboom-prod-dms-documents`, region `ap-south-1`,
server-side encryption SSE-S3, and **no access keys**: the EC2 instance role. That role already has
`s3:GetObject / PutObject / DeleteObject / ListBucket` on the bucket for the DMS, so no new permission is needed.

- The APKs go under their own prefix (`app-releases/matrimony-android/`), never mixed with the DMS document keys
  (`<organization>/<category>/...`).
- **Download link:** a link signed with the server role's temporary credentials stops working when that session ends (some hours),
  so the job asks for 6 hours. With `AWS_CREDENTIALS_ID` (long-lived keys) it asks for 7 days.
- **Consider a separate bucket later.** This bucket holds members' private documents. Keeping app builds in it works, but a dedicated
  bucket (with its own policy and lifecycle rule) separates the two cleanly and lets you hand out build links safely.

## Running it
*Build with Parameters* → set **S3_BUCKET** (and the region / prefix), a **VERSION_NAME**, then Build. Leave **UPLOAD_TO_S3** off to
build without uploading. The result:
- `s3://<bucket>/<prefix>/<version>-b<build>/matrimony-<version>-b<build>.apk` (+ `.sha256`)
- `s3://<bucket>/<prefix>/latest/matrimony-latest.apk`
- the same files as Jenkins build artifacts, and a time-limited download link in the console log (6 hours with the instance role).

## Things to know
- **Branch:** production builds come from `master`. Merge `dev` first, or pick another `BRANCH`.
- **Memory:** the server also runs the production services. The build container is capped (`MEM_LIMIT`, default 6g) and Gradle's heap is set by
  `GRADLE_HEAP` (default 3g), because the project's own `gradle.properties` asks for 8 GB. At 3g the Gradle process was killed mid-build (it needs 4-6 GB). Prefer a quiet moment for the first build, or use a
  separate Jenkins agent.
- **Flutter version:** the published `cirruslabs/flutter` images lag behind (the `:stable` image had Dart 3.12, the app needs 3.13.2+), so the job
  downloads the Flutter version in `FLUTTER_VERSION` (default `3.47.8`) once into the volume `realboom-flutter-sdk-cache`. The image only supplies
  Java and the Android SDK.
- **Android SDK:** kept in the volume `realboom-android-sdk`, so the platform (`platforms;android-37.0`) and the NDK are downloaded
  once, not on every build. The platform is installed before Gradle starts (Gradle installing it itself fails with
  "Failed to find target with hash string 'android-37'"). If `compileSdk` in `android/app/build.gradle.kts` changes, update
  `ANDROID_PLATFORM_PACKAGE` in the Jenkinsfile.
- **Disk space:** the first build downloads the base image, the Flutter SDK and Gradle/Pub caches (several GB). Check `df -h /` before running it.
- **Version code:** the Jenkins build number is the Android version code, so every build is newer than the last.
- **Debug key:** the job fails if the APK ends up signed with the debug key.
- **Caches:** Docker volumes `realboom-flutter-pub-cache` and `realboom-flutter-gradle-cache` keep downloads between builds.
