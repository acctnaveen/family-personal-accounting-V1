# User data safety acceptance test plan

Complete this checklist on a physical Android device before publishing a production release.

## 1. Upgrade an existing installation

1. Install the last released APK and create sample records: ledgers, vouchers, journal entries, family allocations, bank statement rows and merchant rules.
2. Record visible totals and export a backup.
3. Install the new APK over the existing app with **Install/Update**, not uninstall:
   `adb install -r old-release.apk`
   `adb install -r new-release.apk`
4. Open the app and verify the existing records, balances, reports and settings remain.
5. Confirm the app database has upgraded to version 10. Never clear app data during this test.
6. Repeat from the oldest available production APK if one exists. Automated Robolectric tests cover database start versions 1–9 and upgrade them to version 10, but a physical install verifies Android package upgrade behavior.

## 2. Encrypted backup and restore

1. Create an encrypted backup with a passphrase of at least 8 characters.
2. Confirm the exported file is not readable as JSON or plain text.
3. Restore it on the same device and verify the displayed record counts and representative ledger/voucher/report balances.
4. Try a wrong passphrase and a modified/corrupted file. Both must fail before any existing records are deleted.
5. Restore a legacy plaintext JSON backup from an earlier app version and verify compatibility.
6. Keep the passphrase separately. It is not stored by the app and cannot be recovered.

## 3. App lock

1. Ensure Android has a secure screen lock configured.
2. Enable App lock in Settings.
3. Close/reopen the app and verify authentication is required.
4. Test the available biometric and device credential fallback.
5. Cancel authentication and verify accounting screens remain inaccessible.
6. Disable App lock and verify normal app entry resumes.

## 4. Reversal-aware reporting

1. Allocate a posted expense voucher to one or more family members and note family totals.
2. Reverse that voucher using the app's reversal workflow.
3. Verify the original allocation no longer contributes to family member totals and the reversed voucher is not offered for a new allocation.
4. Verify the financial reports include the reversing journal entry and net balances are correct for the selected reporting period.

## 5. Automated checks

CI runs JVM/Robolectric unit tests and Android debug compilation. The migration suite opens databases at versions 1 through 9, applies the remaining migration chain to version 10, and verifies representative original ledger, voucher and journal rows survive. Backup codec tests exercise populated records and encryption integrity.

A green CI run does not replace the physical-device checks above.
