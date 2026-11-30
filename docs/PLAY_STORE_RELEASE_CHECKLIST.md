# Google Play release checklist

## Build configuration completed in this branch

- Compile SDK and target SDK set to Android 16 / API 36.
- Android Gradle Plugin upgraded to 8.9.1 (minimum supported AGP for API 36).
- CI Gradle upgraded to 8.11.1.
- Release signing is restricted to non-pull-request workflow runs.
- Adaptive launcher icon resources are included.

## Required before a production submission

### 1. Signing key

Create a dedicated upload key and keep at least two secure backups. Do not commit the keystore or passwords.

Configure these repository Actions secrets:

- `ANDROID_KEYSTORE_BASE64`: base64-encoded upload keystore file.
- `ANDROID_KEYSTORE_PASSWORD`: keystore password.
- `ANDROID_KEY_ALIAS`: upload-key alias.
- `ANDROID_KEY_PASSWORD`: upload-key password.

Use Play App Signing in Play Console. Keep the upload key separate from the Play app-signing key where possible. Never share the private key or passwords in an issue, pull request, or chat.

### 2. SMS permission declaration

The app uses SMS access only for its core bank-transaction and household money-management workflow. Google Play lists SMS-based money management (for example, budget tracking) as a possible exception for `READ_SMS` and `RECEIVE_SMS`, subject to Play review and approval.

In Play Console, complete the SMS permissions declaration and explain that:
- the app is a personal/family money-management and budgeting app;
- SMS parsing is used to identify bank/UPI transaction messages and prepare reviewable accounting drafts;
- users explicitly enable the feature and grant permission;
- the app does not send SMS;
- messages are processed locally and unrelated messages are ignored;
- imported transactions remain drafts until the user reviews and posts them.

Do not describe this as guaranteed approval. If Google rejects the declaration, remove the restricted permissions and the dependent automatic SMS features before resubmitting.

### 3. Privacy and Data safety

A public privacy-policy URL is required. The policy must match the actual released code and clearly describe:
- SMS permission use and local processing;
- financial transaction and ledger data stored on the device;
- user-initiated JSON backup/export and restore;
- how users can delete app data by clearing app storage/uninstalling and how exported backup files must be deleted separately;
- developer/support contact details.

Complete the Play Console Data safety form from the final manifest, merged manifest, SDK behavior and policy declaration. Do not claim that data is never shared without checking the final build and every included SDK.

### 4. Store listing and testing

- Confirm final app name, developer name, support email and public privacy-policy URL.
- Upload a 512 × 512 PNG store icon and phone screenshots.
- Complete app access instructions (if any), ads declaration, target audience, content rating and financial-features declarations.
- Test the release build on a clean install and an upgrade install.
- Test SMS permission denied/granted flows, manual CSV import, voucher posting/reversal, backups and restore, reports, and bank reconciliation.
- Verify that app data survives an in-place app update and that backup restore remains usable.
- Start with an internal testing track, then closed testing if required by the Play Console account, before production rollout.

## Build artifacts

After signing secrets are configured, run the Android Build workflow on `main` (or use workflow dispatch). It will upload:
- `app-release.aab` — Play Console upload artifact.
- `app-release.apk` — signed APK for direct installation/testing.

The version code is derived from the GitHub Actions run number. Record the uploaded version code and never reuse it for a later Play release.
