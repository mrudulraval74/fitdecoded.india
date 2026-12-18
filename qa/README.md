# QA suites

Reusable checks added during the release QA pass (December 2026). See the certification report for results.

## Database access and privacy (`qa/db`)

Applies every migration in `supabase/migrations` to a throwaway local Postgres (with small stand-ins for Supabase's
roles and `auth` schema) and checks that:

- every table has row-level security on, and the anonymous API role can't read any table;
- a signed-in user who isn't the owner sees and changes nothing (devices, payments, config, dashboard, gym portal);
- the owner sees everything;
- the AI cost and per-network totals are exact past the API's 1000-row page and only the server can read them;
- deleting an account leaves no email or account ID on the user's installs.

```bash
sudo apt install postgresql   # once
qa/db/run.sh
```

## Owner console and public pages (`qa/console`)

Browser checks with Playwright and axe-core: login, privacy and delete-account pages at phone (360), tablet (768) and
desktop (1440) widths, light and dark, for horizontal overflow, console errors, WCAG 2.2 AA (axe), tap-target size,
form validation, the offline error message, password-reset mode, keyboard order and the footer link.

```bash
cd owner-web && VITE_SUPABASE_URL=http://127.0.0.1:54329 VITE_SUPABASE_ANON_KEY=x npx vite build --outDir /tmp/ow-dist
npx vite preview --outDir /tmp/ow-dist --port 4179 &
cd ../qa/console && npm i playwright axe-core && node console_qa.js http://127.0.0.1:4179 ./shots
```

The backend address is deliberately unreachable: the run covers the screens a visitor sees before signing in and the
"server unreachable" path. Signed-in console pages need a test Supabase project and owner account.

## Privacy policy copies (`tools/privacy`)

`python3 tools/privacy/build_privacy_html.py --check` fails if the app's copy or the hosted page differs from
`docs/PRIVACY_POLICY.md`.
