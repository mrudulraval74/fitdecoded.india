# Accounts, cloud sync and Google sign-in: one-time setup

When Supabase (`supabase.url` and `supabase.key`) is configured and `accounts.enabled=true`, signing in (email or Google) is **required** to unlock FitDecoded and enables end-to-end encrypted cloud sync. Offline-only builds can set `accounts.enabled=false` (or leave Supabase keys blank) in `local.properties`. These steps switch on sign-in and encrypted sync for your Supabase project (`vtbdxjrsnzikdshcpuvu`).

## 1. Database and storage (required for cloud sync and account deletion)

1. Open **Supabase Dashboard › SQL Editor › New query**.
2. Paste the contents of [`SUPABASE_SETUP.sql`](SUPABASE_SETUP.sql) and click **Run**.

The script creates a private `backups` bucket, with rules so that each user can only read and write their own folder. It also adds the `delete_user()` function that the app's **Delete account** button uses.

## 2. Email settings (strongly recommended before launch)

- **Authentication › Providers › Email**: leave *Confirm email* on, so people must verify their address.
- **Authentication › SMTP Settings**: add your own SMTP provider (for example Resend, Brevo or SES). Supabase's built-in mailer only sends a few emails per hour, which isn't enough for real users.
- **Authentication › URL Configuration**: set *Site URL* to your website (for example the VERIQON site). The email confirmation and password-reset links land there.

## 3. Google sign-in (optional)

1. **Google Cloud Console › APIs & Services › OAuth consent screen**: set up the consent screen with app name *FitDecoded*, a support email, the privacy policy URL and the developer *VERIQON TECHNOLOGIES*.
2. **Credentials › Create credentials › OAuth client ID** and create three clients:
   - **Web application**. Copy its *Client ID*; this is the one the app uses.
   - **Android**, package `com.fitdecoded.india`, SHA-1 `99:4F:51:9C:86:6F:D2:31:C1:B4:41:03:45:BB:C2:C8:C8:08:7C:F8`. This is the debug key on this PC.
   - **Android**, same package, with the SHA-1 of the **Play app signing key**. Find it in Play Console › *Test and release › App integrity* after the first upload.
3. **Supabase › Authentication › Providers › Google**: enable it, then paste the **Web client ID** and its secret. Add the Android client IDs under *Authorized Client IDs*.
4. In `local.properties`, add:
   ```properties
   google.web.client.id=<the Web client ID>
   ```
   Then rebuild. The **Continue with Google** button only appears once this is set.

## How sync works

- After any change, the phone builds a backup, encrypts it with the user's **sync passphrase** (PBKDF2 → AES-256-GCM) and uploads it about 30 seconds later, but only when online.
- The passphrase never leaves the phone. It's stored encrypted with the Android Keystore. If it's forgotten, the cloud copy can't be decrypted. That's by design.
- If the cloud copy changed on another device:
  - **This phone has no unsynced changes:** the app offers *Update available*.
  - **This phone also changed:** that's a *conflict*, and the user chooses which copy to keep.
  - In both cases the replaced copy is kept as a safety backup on the phone.
- **Current limit (phase 1):** sync works on the whole dataset, so if two phones are edited at the same time, the user picks one side. Merging individual records needs record IDs that are unique across devices, which requires a database migration. That's planned as phase 2.
