# FitDecoded launch: everything you do by hand

App version 1.12.0 (code 76) · checked in the code on 1 January 2027

This is the full list of jobs that only you can do, because they need your accounts, cards, bank details or company papers. Do them in the order below: later steps need things from earlier ones.

When you finish a step that says **Tell Claude**, send that message. Claude then does the code or server part.

Menu names on Google, Supabase and email websites change from time to time. If a name here doesn't match exactly, look for the closest one.

---

## Before you start: costs and time

Prices are rough, checked in Dec 2026. Check the real price on each site before you pay.

| Item | Cost | When you pay | Needed? |
|---|---|---|---|
| Domain name (for example `veriqon.in` or `veriqon.com`) | About ₹500–₹1,200 a year | Now | Yes, for a real company email |
| Mailbox for `support@` (Zoho Mail or Google Workspace) | Zoho: free plan or about ₹60–₹100 per user a month. Google Workspace: about ₹140–₹160 per user a month | Monthly | Yes |
| Email sending service for the app (Brevo or Resend) | Free plan is enough to start (Brevo about 300 emails a day) | Free | Yes |
| Google Play developer account | $25 (about ₹2,100), paid once | Once | Yes |
| D-U-N-S number (to register as a company) | Free | Once | Only for an organisation account |
| Google Cloud billing (Gemini AI, Pub/Sub) | Pay for what you use. Pub/Sub is close to ₹0. AI depends on users | Monthly, by card | Yes |
| Supabase Pro plan | $25 a month (about ₹2,100) | Monthly | Strongly recommended (see step 5) |
| Google's fee on subscriptions | 15% of each subscription payment | Taken from your income | Automatic |

You need these with you:
- A credit or debit card that works for international payments (for Google and Supabase).
- Your company documents: company name **VERIQON TECHNOLOGIES**, address and phone number, PAN, and GST number if you have one.
- A bank account in the company's name (for Play income).
- An Android phone and 12 tester email addresses (friends or family) if you register as a personal account.

**Time:** D-U-N-S can take up to about 30 days. Google's identity check takes a few days. A personal Play account needs a 14-day closed test. Start steps 1 and 6 today.

---

## Step 1. Buy a domain and a company mailbox

This gives you addresses like `support@veriqon.in`. Play Store users see this address, and people send account-deletion requests to it.

1. **Buy the domain.**
   1. Go to a registrar such as GoDaddy, Hostinger, Namecheap or BigRock.
   2. Search for your name, for example `veriqon.in` or `veriqon.com`, and buy it for 1 year or more.
   3. Turn on auto-renew. If the domain expires, your email stops working.
2. **Create the mailbox.** Pick one.
   - **Zoho Mail** (cheaper): go to zoho.com/mail and choose a plan. During setup, add your domain.
   - **Google Workspace**: go to workspace.google.com and choose Business Starter. During setup, add your domain.
3. **Prove you own the domain.** The mail site shows a **TXT** record.
   1. Open your registrar › your domain › **DNS** (it may be called "Manage DNS").
   2. Add the TXT record exactly as shown, wait 5–30 minutes, then press **Verify** on the mail site.
4. **Point mail to the mailbox.** The mail site shows **MX** records. Add them all in the same DNS page and delete any old MX records.
5. **Create these addresses:**
   - `support@<your domain>`: for the store listing, users and account-deletion requests.
   - Optional: `admin@<your domain>` for company use. Your owner-console login stays as it is; don't change it.
6. **Test it.** From your Gmail, send an email to `support@` and reply to it.

---

## Step 2. Email from the app (password reset)

Supabase's built-in mail only sends to your own team and only a few emails an hour. Real users need a sending service. This uses **Brevo**; Resend works the same way.

1. **Create the account.** Sign up at brevo.com with `admin@` or `support@`.
2. **Add your domain.** Go to Brevo › **Senders, Domains & Dedicated IPs** › **Domains** › **Add a domain** and enter your domain. Brevo shows several DNS records: **SPF (TXT)**, **DKIM (TXT or CNAME)** and **DMARC (TXT)**.
   - Add each one in your registrar's DNS page.
   - If you already have an SPF record from step 1, **don't add a second one**. Merge them into one line. Example: `v=spf1 include:zoho.in include:spf.brevo.com ~all` (use the exact values your providers give).
   - For DMARC, start with `v=DMARC1; p=none; rua=mailto:support@<your domain>`.
   - Press **Authenticate** in Brevo. All the records must show green.
3. **Add the sender.** Go to **Senders** › **Add a sender**. Name: **FitDecoded** (or VERIQON TECHNOLOGIES). Email: `no-reply@<your domain>`.
4. **Get the SMTP login.** Go to Brevo › **SMTP & API** › **SMTP**. Write down:
   - Host: `smtp-relay.brevo.com`
   - Port: `587`
   - Login (an email-like ID)
   - Press **Generate a new SMTP key** and copy the key. It's shown only once.
5. **Put it in Supabase.** Go to Supabase dashboard › your project › **Authentication** › **Emails** › **SMTP Settings** and turn on **Enable custom SMTP**. Fill in:
   - Sender email: `no-reply@<your domain>`
   - Sender name: `FitDecoded`
   - Host, Port (587), Username (the Brevo login) and Password (the SMTP key)
   - Then **Save**.
6. **Set the website.** Go to Supabase › **Authentication** › **URL Configuration**.
   - **Site URL**: your website, for example `https://veriqon.in`, or your owner-console address if you have no site yet.
   - Under **Redirect URLs**, make sure `fitdecoded://auth-callback` is listed. Add it if it's missing.
7. **Optional: make the reset email look nice.** Go to Supabase › **Authentication** › **Emails** › **Templates** › **Reset Password**. Change the subject to "Reset your FitDecoded password" and add your company name at the bottom.
8. Keep **Confirm email** on. New users then get a mail with a link, so this step must work before launch.

**Tell Claude:** "SMTP is set up, test password reset to <an email address>". Claude sends a test reset from the app and checks the email arrives and isn't in spam.

---

## Step 3. Google Cloud project and billing

One Google Cloud project holds the Gemini key, the payment-check account, the Pub/Sub topic and the Drive login.

1. **Choose the Google account.** Go to console.cloud.google.com and sign in with the Google account you'll use for the company. Use the same account for Play Console in step 6 if you can.
2. **Find or create the project.** Look at the project picker at the top.
   - If AI Studio already made a project for your Gemini key, use that one.
   - If not, choose **New project** and name it `fitdecoded`.
   - Write down the **Project ID**.
3. **Add billing.** Go to **Billing** › **Link a billing account** › **Create billing account**. Enter the company details and your card.
4. **Set a budget alarm.** Go to **Billing** › **Budgets & alerts** › **Create budget**. Set, for example, ₹3,000 a month with alerts at 50%, 90% and 100%. You get an email before costs grow.

---

## Step 4. Gemini paid tier and a new API key

The free tier has low limits, and Google may use free-tier requests to improve its products. Your requests include users' health data, so use the paid tier.

1. **Link billing to the key's project.** Go to aistudio.google.com › **Get API key** (or **Dashboard** › **API keys**). Find the project from step 3 and choose **Set up billing**. Link the billing account; the project then moves to a paid tier.
2. **Make a new key.** The old one was shared during development, so replace it. Choose **Create API key** in that project and copy it.
3. **Put the key in Supabase.** Go to Supabase dashboard › **Edge Functions** › **Secrets**. Edit `GEMINI_API_KEY`, paste the new key and save.
4. **Test it.** On your phone, ask the AI coach a question. It should answer.
5. **Delete the old key.** Back in AI Studio, delete the old key. If you don't know which one is old, delete every key except the one you just made.
6. **Check prices.** Open ai.google.dev/gemini-api/docs/pricing. Compare the prices of `gemini-3.1-flash-lite` and `gemini-3.5-flash` with the owner console's AI price table, and fix any that differ. The 3.5 Flash price came from secondary sources, so check it first.

**Tell Claude:** "new Gemini key is set" if you want a server-side check.

---

## Step 5. Supabase plan and safety

1. **Upgrade to Pro.** Go to Supabase dashboard › **Organization** › **Billing** › **Pro plan** (about $25 a month).
   - On the free plan, a project with no activity for a week is paused, and then the app stops working.
   - Pro also gives daily backups.
2. **Turn on leaked-password protection.** Go to **Authentication** › **Policies** (or Attack Protection) › **Leaked password protection**. This option is on the Pro plan.
3. **Keep the secrets safe.** Keep these files off this PC as well, for example in a password manager:
   - `keystore/fitdecoded-upload.jks` and `keystore.properties`: the app signing key. If you lose it, updating the app gets very hard.
   - `local.properties`.

---

## Step 6. Google Play Console account

1. **Choose the account type.**
   - **Organisation** (recommended for VERIQON TECHNOLOGIES): needs a **D-U-N-S number** and skips the 12-tester rule.
     1. Go to dnb.com › "Get a D-U-N-S Number" (free) and apply with the company details exactly as written on your papers.
     2. It can take up to about 30 days. Start now.
   - **Personal**: faster to open, but you must run a closed test with **12 testers for 14 days** in a row before going live (step 9).
2. **Register.** Go to play.google.com/console, sign in and choose the account type. Pay the $25 fee and complete **identity verification** (ID and address; it takes a few days). Use `support@<your domain>` as the contact email.
3. **Set up payments.** Go to Play Console › **Settings** › **Payments profile** (or Monetization setup) and fill in:
   - Company name and address
   - **PAN**, and **GST** if you have it
   - Bank account in the company's name
   
   Google sends a small test deposit to confirm the bank. Without this, you can't sell subscriptions.
4. Ask your CA how Google's subscription income and GST should be shown in your accounts.

---

## Step 7. Create the app and fill in the forms

1. **Create the app.** In Play Console › **Create app**, enter:
   - Name: **FitDecoded**
   - Language: English (India)
   - App or game: **App**
   - Free or paid: **Free** (Pro is sold inside the app)
2. **Fill in the listing and the forms** using `docs/PLAY_STORE.md`, which has the ready-made answers:
   - §2 Store listing: descriptions, screenshots, icon and feature graphic.
   - §3 App content: privacy policy URL, ads (No), app access, content rating, target audience 18+, health apps.
   - §4 Data safety form.
   - §5 Health Connect permissions declaration.
3. **Use these website addresses:**
   - Privacy policy: `https://veriqontechnologies.in/privacy-policy/`
   - Account deletion: `https://veriqontechnologies.in/delete-account/`
4. **Reviewer login.** In **App access**, add a test email and password so reviewers can sign in. Create this account in the app first, confirm its email, add some sample days, and give it Pro in the owner console for 90 days.

---

## Step 8. Subscriptions in Play Console

You can do this only after a first build has been uploaded (step 9, part 1). Do those together.

1. **Create the product.** Go to **Monetize with Play** › **Products** › **Subscriptions** › **Create subscription**.
   - Product ID: **`fitdecoded_pro`** (exactly this)
   - Name: FITDECODED Pro
2. **Add five base plans.** All are **auto-renewing**. The IDs must be exactly these:

   | Base plan ID | Billing period | Price in India |
   |---|---|---|
   | `weekly` | 1 week | ₹30 |
   | `monthly` | 1 month | ₹100 |
   | `quarterly` | 3 months | ₹250 |
   | `half-yearly` | 6 months | ₹450 |
   | `yearly` | 1 year | ₹800 |

   For other countries, let Google convert the prices.
3. **Don't create any free-trial offer.** The app has its own free trial with no card. If `trial-3d` exists, deactivate it.
4. **Activate** all five base plans.
5. **Add license testers.** Go to **Settings** › **License testing** and add your own Gmail and your testers' Gmail addresses. They can buy without being charged.

---

## Step 9. First upload and testing

1. **Get the upload file.** Ask Claude: "build the AAB". Claude builds `app/build/outputs/bundle/release/app-release.aab`.
2. **Make a closed test.** Go to **Test and release** › **Testing** › **Closed testing** › **Create track**.
   - Add testers by email: at least 12 if you have a personal account.
   - Upload the `.aab`. Accept **Play App Signing** when asked.
3. **Send the link.** Send the testers' opt-in link and ask them to install and use the app. With a personal account they must stay opted in for **14 days in a row**.
4. **Copy the app-signing SHA-1.** Go to **Test and release** › **App integrity** › **App signing** and copy the **SHA-1** of the **App signing key certificate**. You need it in step 11.
5. **Test a purchase.** With a license-tester account, buy each plan once. It isn't charged, and test subscriptions renew every few minutes.

**Tell Claude:** "app-signing SHA-1 is <value>".

---

## Step 10. Let the server check real payments

Without this, the server doesn't know a user paid. Paying users then get only the free ₹5 AI, and gym commissions aren't recorded.

1. **Turn on the Play API.** In Google Cloud console, choose your project. Go to **APIs & Services** › **Library**, search for **Google Play Android Developer API** and choose **Enable**.
2. **Create the service account.**
   1. Go to **IAM & Admin** › **Service accounts** › **Create service account**.
   2. Name it `play-billing` and choose **Create and continue**, then **Done**. It needs no Cloud roles.
3. **Download its key.** Open `play-billing` › **Keys** › **Add key** › **Create new key** › **JSON**. A file downloads. Keep it secret.
4. **Give it Play access.** In Play Console › **Users and permissions** › **Invite new users**, paste the service account's email (it ends in `iam.gserviceaccount.com`).
   - Under **App permissions**, add FitDecoded with **View financial data** and **Manage orders and subscriptions**.
   - Choose **Invite user**. It can take up to 24 hours to start working.
5. **Put the key in Supabase.** Go to Supabase › **Edge Functions** › **Secrets** › **Add new secret**.
   - Name: `GOOGLE_SERVICE_ACCOUNT_JSON`
   - Value: open the JSON file in Notepad and paste **all** of it.
   - Save.
6. **Set up instant updates** for renewals, cancellations and refunds.
   1. Make a long random password, for example from a password manager, 40+ letters and numbers. Call it the **webhook secret**.
   2. In Supabase › **Edge Functions** › **Secrets**, add `RTDN_SECRET` with that value.
   3. In Google Cloud › **Pub/Sub** › **Topics** › **Create topic**, name it `play-billing`.
   4. Open the topic › **Permissions** › **Add principal**:
      - Principal: `google-play-developer-notifications@system.gserviceaccount.com`
      - Role: **Pub/Sub Publisher**
   5. In the topic, go to **Subscriptions** › **Create subscription**. Choose type **Push**. Endpoint: `https://<project-ref>.supabase.co/functions/v1/billing-webhook-google-rtdn?secret=<webhook secret>`.
      - Your project ref is in Supabase › **Project Settings** › **General** › **Reference ID**.
   6. In Play Console › **Monetize with Play** › **Monetization setup** › **Real-time developer notifications**:
      - Topic name: `projects/<your Google Cloud project ID>/topics/play-billing`
      - Notification content: **Subscriptions, voided purchases, and all one-time products**
      - Save, then press **Send test notification**.

**Tell Claude:** "payment check secrets are set". Claude deploys `app-sync` and `billing-webhook-google-rtdn` and checks that a test purchase shows as verified in the owner console.

---

## Step 11. Google Drive backup

Do this after step 9, because you need the app-signing SHA-1.

1. **Turn on the Drive API.** In Google Cloud console (same project), go to **APIs & Services** › **Library**, search for **Google Drive API** and choose **Enable**.
2. **Set up the OAuth consent screen.** Go to **APIs & Services** › **OAuth consent screen** (or Google Auth Platform › Branding) and fill in:
   - App name: **FitDecoded**
   - Support email: `support@<your domain>`
   - Logo (optional)
   - App home page and **privacy policy** URL (step 7)
   - Authorised domain: your domain and your owner-console site's domain
   - Developer contact: `support@`
3. **Add the scope.** Go to **Data access** (Scopes) › **Add or remove scopes** and add `https://www.googleapis.com/auth/drive.appdata` only. This is the app's own hidden folder in Drive; it can't see the user's other files.
4. **Make two Android login clients.** Go to **Credentials** (Clients) › **Create credentials** › **OAuth client ID** › **Android**.
   - Client 1:
     - Package name: `com.fitdecoded.india`
     - SHA-1: `D8:51:2F:F8:8A:C1:7C:16:BA:FA:1E:AC:27:30:55:B5:2F:1A:E1:81` (your upload key; the build on your phone uses it)
   - Client 2:
     - Package name: `com.fitdecoded.india`
     - SHA-1: the **app-signing SHA-1** from step 9, part 4 (the builds people get from Play use it)
5. **Publish.** Go to **Audience** (or OAuth consent screen) › **Publishing status** › **Publish app** › **In production**.
   - `drive.appdata` doesn't need Google's long review.
   - If Google asks for verification, follow its steps (usually checking your domain and privacy policy).

**Tell Claude:** "Drive OAuth is done". Claude turns Drive backup back on, rebuilds, and tests backup and restore on your phone.

---

## Step 12. Owner console settings before launch

1. **Turn off test payments.** Go to Owner console › **Settings** › **Payments** and press **Save payments**. If it was still in test mode, this sets it to Google Play. The app itself has had no test checkout since 1.11.18.
2. **Check the AI settings.** Go to Owner console › **AI** and check:
   - Allowances: trial ₹3, free ₹5, weekly ₹10, paid ₹40
   - Free monthly ceiling: ₹500
   - Default model: `gemini-3.1-flash-lite`; premium model: `gemini-3.5-flash`
3. **Check the plans.** Go to Owner console › **Plans** and check the five plans and prices match Play Console.

**Then:** merge the launch pull request and run *Actions › Build AAB for Play* on `main` (see the README).

---

## Step 13. Go live

1. **Get production access** (personal accounts only). After 14 days of closed testing, go to Play Console › **Dashboard** › **Apply for production** and answer the questions about your test.
2. **Upload the launch build.** Go to **Test and release** › **Production** › **Create new release**, upload the launch `.aab` from step 12, and write the release notes.
3. **Roll out.** Choose **Review release** › **Start rollout to Production**. Google's review usually takes a few days.
4. **After launch, check:**
   - A real purchase shows as **verified** in the owner console's income page.
   - A password-reset email arrives.
   - Your Google Cloud budget emails, to watch AI cost.

---

## Quick checklist

- [ ] 1. Domain bought, `support@` mailbox working
- [ ] 2. Brevo set up, DNS green, Supabase SMTP saved, test reset email received
- [ ] 3. Google Cloud project with billing and a budget alert
- [ ] 4. Gemini on the paid tier, new key in Supabase, old key deleted, prices checked
- [ ] 5. Supabase Pro, leaked-password protection on, keystore backed up
- [ ] 6. Play Console account verified, payments profile and bank done
- [ ] 7. App created, listing and all App content forms filled
- [ ] 8. `fitdecoded_pro` with 5 active base plans, license testers added
- [ ] 9. Closed test running, app-signing SHA-1 sent to Claude
- [ ] 10. Service account and RTDN set, test purchase verified
- [ ] 11. Drive OAuth done, backup tested
- [ ] 12. Owner console on Google Play mode, launch AAB built
- [ ] 13. Production release live
