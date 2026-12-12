# Google Play release checklist

Status snapshot: 12 December 2026.

## Build and signing

- [x] CI builds the Android debug APK.
- [x] CI has produced a signed release APK and Android App Bundle (AAB) using the configured release-signing secrets (latest confirmed signed build: main workflow run #836).
- [x] CI verifies the release APK/AAB artifacts and signing output.
- [ ] Upload the AAB to an internal testing track and install from Play testing.
- [ ] Complete a real-device smoke test on supported Android versions.
- [ ] Keep the upload keystore and recovery copy offline; never commit signing material.

## SMS-based money-management permission

The app declares READ_SMS and RECEIVE_SMS to import bank/UPI transaction messages for its core personal-money-management functionality.

Google Play treats SMS permissions as restricted, sensitive permissions. Its policy lists SMS-based money management (for example, budget tracking) as a possible permitted use for READ_SMS, RECEIVE_SMS and related SMS permissions. This is subject to Play Console declaration and review/approval; eligibility is not automatic. See the official [SMS/Call Log permission policy](https://support.google.com/googleplay/android-developer/answer/10208820?hl=en) and [sensitive-information requirements](https://support.google.com/googleplay/android-developer/answer/16558241).

Before production publication:

1. Complete the SMS permissions declaration in Play Console and select the SMS-based money-management use case if it is available for this app.
2. Provide the in-app prominent SMS disclosure and obtain affirmative consent before requesting READ_SMS or RECEIVE_SMS. The Settings screen contains a disclosure gate; verify it on a clean install and after permission revocation.
3. Explain that SMS transaction tracking is a core personal-finance feature and why inbox/received-message access is required.
4. Make the Play Store description prominently describe the SMS-based money-management functionality.
5. Publish a clear privacy policy explaining which SMS messages are scanned, which financial details are retained, local processing, retention, backup and user controls.
6. Complete the Data safety form accurately for SMS and financial information, including all bundled SDKs.
7. Do not distribute a Play build that requests these restricted permissions until Play Console review confirms approval.
8. Do not use SMS data for advertising, profiling, unrelated analytics or sharing personal SMS history.

If Google Play does not approve the declaration, remove SMS permissions and the SMS receiver from the Play-distributed build before publication. Keep manual transaction entry and supported CSV bank-statement import available. Do not attempt to bypass a denied permission.

## Privacy and data protection

- [x] App PIN lock is implemented using a salted password-derived verifier.
- [x] Optional biometric unlock is implemented through AndroidX Biometric; the app does not store biometric templates.
- [x] Exported backups use password-derived AES-256-GCM encryption.
- [ ] Complete physical-device backup/restore round-trip, wrong-password, corrupted-file and interrupted-restore tests.
- [ ] Decide separately whether live Room database encryption is required. The current app lock is not database encryption; the live Room database is not separately encrypted by the app.
- [x] The app manifest does not declare INTERNET permission and the current product does not provide cloud sync.
- [x] Add a draft privacy policy with developer contact details, local-data handling, SMS use, backups, retention and deletion disclosures; add a full in-app Privacy Policy screen and a link before SMS consent.\n- [ ] Enable GitHub Pages for this repository, deploy the policy at a stable HTTPS URL, and add that URL to the Play Store listing and Play Console App content page.
- [ ] Verify the Data safety form against the exact release APK/AAB and all bundled SDKs.
- [ ] Treat legacy unencrypted JSON backup files as sensitive and verify their restore path.

## Functional acceptance

- [ ] Fresh install and first-launch welcome screen.
- [ ] Existing installation upgrade without loss of local data.
- [ ] Voucher creation, validation, numbering, reversal and re-posting for every supported voucher type.
- [ ] Trial Balance, P&L, Balance Sheet, Cash Flow and drill-down against a hand-calculated sample book.
- [ ] SMS inbox import with date filters, disclosure consent, duplicate handling and draft review.
- [ ] Bank CSV import, matching and reconciliation with real sample statements.
- [ ] Confirm bank transfers and credit-card settlements do not double-count income or expenses.
- [ ] Backup/restore round trip including merchant category rules and personal loan accounts.
- [ ] Test restore from older backup formats and versions.
- [ ] Verify opening balance entry and correction through reversal/replacement.
- [ ] Verify biometric unlock and PIN fallback on physical devices.
- [ ] Verify all Reports Centre routes, date filters, exports and drill-downs.
- [ ] Verify app behaviour with a large transaction history and on supported Android versions.


## Release readiness audit — 12 December 2026

### Current repository evidence
- [x] compileSdk 36 and targetSdk 36 (Android 16); minSdk 26.
- [x] Current manifest requests READ_SMS and RECEIVE_SMS only for SMS permission groups; it does not request SEND_SMS or INTERNET.
- [x] SMS permissions are requested only after an in-app disclosure and affirmative user action. The user can continue without SMS access.
- [x] First-run permission setup and SMS Settings both explain restricted Android settings and provide an App Info / permission-settings path.
- [x] A full Privacy Policy screen is accessible from Settings.
- [x] The first-run SMS consent screen links to the public policy URL before asking for SMS permission.
- [x] A public HTML privacy policy page and GitHub Pages deployment workflow are included in the release branch.
- [ ] GitHub Pages must be enabled once in repository Settings > Pages > Build and deployment > Source: GitHub Actions. The workflow uses GITHUB_TOKEN and cannot self-enable Pages on a repository where Pages is not already enabled.
- [ ] After merge and deployment, verify https://acctnaveen.github.io/family-personal-accounting-V1/privacy-policy/ is publicly accessible without login, on mobile and desktop.
- [ ] Add the verified public policy URL to the Play Store listing and Play Console App content.

### Permission prompt behaviour — important
Android does not automatically display runtime permission dialogs at installation time. The app must first explain why the permission is needed, obtain an affirmative user action, and then call Android's runtime permission API. This app follows that pattern: first-run setup displays the disclosure and a Read Privacy Policy link; the user checks consent and taps Allow SMS Permissions; Android then displays the system permission dialog. Do not force-request SMS access before consent or attempt to bypass Android restrictions.

READ_SMS and RECEIVE_SMS are hard-restricted Android permissions. A sideloaded APK may not be allowed to grant them even if the user opens App Info. The installer must allow-list the permissions. A Play Store install can make them available only after the required Google Play SMS permission declaration is reviewed and approved. The app's restricted-settings help cannot override installer allow-listing.

### Google Play Console — required publisher actions
- [ ] Verify developer account identity, public developer contact details and app ownership.
- [ ] Submit the SMS permissions declaration for READ_SMS and RECEIVE_SMS. The policy lists SMS-based money management (for example, budget tracking) as a possible exception, subject to review and approval. Approval is not guaranteed.
- [ ] Provide reviewer instructions and a short video demonstrating the core money-management/SMS draft workflow if requested by Play Console.
- [ ] Complete the Data safety form based on the final AAB, exact data flows and every bundled SDK. Keep it consistent with the privacy policy.
- [ ] Complete App access (no online login is currently implemented), target audience, content rating, ads declaration, app category, store listing, screenshots, feature graphic and contact details.
- [ ] If the Play Console account is a personal developer account created after 13 November 2023, run a closed test with at least 12 testers continuously opted in for at least 14 days, then apply for production access. Otherwise, follow the testing requirement shown for this account in Play Console.
- [ ] Enrol in Play App Signing, verify the upload key and retain a secure offline recovery copy.
- [ ] Review Play pre-launch report, Android vitals, crash/ANR results and device compatibility before rollout.

### Physical-device acceptance still required
- [ ] Clean install from the Play internal testing track; verify the Android system permission prompt appears after affirmative consent.
- [ ] Test Allow, Deny, Don't ask again / permanent denial, permission revocation, Android restricted settings, and re-entry to the app on Android 13+ and Android 16.
- [ ] Verify app remains fully usable for manual vouchers, reports and statement imports when SMS permissions are denied.
- [ ] Test fresh install, upgrade install, database migration, backup/restore, wrong backup password and corrupted backup.
- [ ] Test release AAB installation via Play internal testing, not only a locally sideloaded APK.

### Production release gate
A successful GitHub Actions run proves build/test steps only. It does not mean Google Play has approved SMS permissions or that the app has passed Play policy review. Do not publish to production until the SMS declaration, public privacy policy, Data safety, store listing, testing-track and physical-device gates above are complete.
