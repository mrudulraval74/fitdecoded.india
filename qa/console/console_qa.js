const { chromium } = require('playwright');
const fs = require('fs');
const axeSrc = fs.readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8');
const BASE = process.argv[2] || 'http://127.0.0.1:4179';
const OUT = process.argv[3] || 'qa-shots'; fs.mkdirSync(OUT, { recursive: true });
const sizes = { phone: { width: 360, height: 740 }, tablet: { width: 768, height: 1024 }, desktop: { width: 1440, height: 900 } };
const results = [];
const rec = (name, pass, detail = '') => { results.push({ name, pass, detail }); console.log(`${pass ? 'PASS' : 'FAIL'}  ${name}${detail ? '  — ' + detail : ''}`); };
(async () => {
  const browser = await chromium.launch();
  for (const [label, vp] of Object.entries(sizes)) {
    for (const scheme of ['light', 'dark']) {
      const ctx = await browser.newContext({ viewport: vp, colorScheme: scheme });
      const page = await ctx.newPage();
      const errors = [];
      page.on('console', (m) => { if (m.type() === 'error') errors.push(m.text()); });
      page.on('pageerror', (e) => errors.push(String(e)));
      for (const [pname, path] of [['login', '/'], ['privacy', '/privacy/'], ['delete-account', '/delete-account/']]) {
        await page.goto(BASE + path, { waitUntil: 'networkidle' });
        await page.waitForTimeout(400);
        const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
        rec(`${pname} ${label} ${scheme}: no horizontal scroll`, overflow <= 0, `overflow ${overflow}px`);
        await page.screenshot({ path: `${OUT}/${pname}-${label}-${scheme}.png`, fullPage: pname !== 'privacy' });
        if (scheme === 'light') {
          await page.addScriptTag({ content: axeSrc });
          const axe = await page.evaluate(async () => (await window.axe.run(document, { runOnly: ['wcag2a', 'wcag2aa', 'wcag21aa', 'wcag22aa'] })).violations.map((v) => `${v.id}(${v.impact})x${v.nodes.length}`));
          rec(`${pname} ${label}: WCAG 2.2 AA axe scan`, axe.length === 0, axe.join(', '));
        }
        // Small tap targets on phone
        if (label === 'phone' && scheme === 'light') {
          const small = await page.evaluate(() => [...document.querySelectorAll('a,button,input')].filter((e) => { const r = e.getBoundingClientRect(); return r.width > 0 && (r.height < 24 || r.width < 24); }).map((e) => (e.textContent || e.getAttribute('placeholder') || e.tagName).trim().slice(0, 30) + ` ${Math.round(e.getBoundingClientRect().width)}x${Math.round(e.getBoundingClientRect().height)}`));
          rec(`${pname} phone: tap targets at least 24px (WCAG 2.5.8)`, small.length === 0, small.join('; '));
        }
      }
      rec(`${label} ${scheme}: no console errors on load`, errors.length === 0, errors.slice(0, 3).join(' | '));
      await ctx.close();
    }
  }
  // Functional: login form
  const ctx = await browser.newContext({ viewport: sizes.phone });
  const page = await ctx.newPage();
  await page.goto(BASE + '/', { waitUntil: 'networkidle' });
  await page.getByRole('button', { name: 'Sign in' }).click();
  const invalid = await page.evaluate(() => document.querySelector('input[type=email]').validity.valueMissing);
  rec('login: empty submit is blocked with a required-field prompt', invalid === true);
  await page.fill('input[type=email]', 'not-an-email');
  await page.fill('input[type=password]', 'x');
  await page.getByRole('button', { name: 'Sign in' }).click();
  const typeMismatch = await page.evaluate(() => document.querySelector('input[type=email]').validity.typeMismatch);
  rec('login: invalid email is rejected before sending', typeMismatch === true);
  await page.fill('input[type=email]', 'owner@example.com');
  await page.fill('input[type=password]', 'wrong-password');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await page.waitForSelector('.alert', { timeout: 15000 });
  const msg = (await page.textContent('.alert')).trim();
  rec('login: server unreachable shows a plain-language error', !/fetch|TypeError|network ?error|AuthRetryable/i.test(msg) && msg.length > 10, `"${msg}"`);
  await page.screenshot({ path: `${OUT}/login-offline-error-phone.png` });
  const btnEnabled = await page.getByRole('button', { name: 'Sign in' }).isEnabled();
  rec('login: button is usable again after the error', btnEnabled);
  await page.getByText('Forgot password?').click();
  const resetTitle = await page.textContent('h2');
  const pwHidden = (await page.locator('input[type=password]').count()) === 0;
  rec('login: "Forgot password?" switches to reset mode', /Reset your password/.test(resetTitle) && pwHidden);
  await page.getByText('Back to sign in').click();
  rec('login: "Back to sign in" returns', /Welcome back/.test(await page.textContent('h2')));
  // Keyboard: tab order reaches every control
  await page.goto(BASE + '/', { waitUntil: 'networkidle' });
  const order = [];
  for (let i = 0; i < 5; i++) { await page.keyboard.press('Tab'); order.push(await page.evaluate(() => { const a = document.activeElement; return a.tagName + ':' + (a.getAttribute('type') || a.textContent.trim().slice(0, 20)); })); }
  rec('login: keyboard Tab order reaches email, password, sign in, forgot password', order.join(',').includes('password') && order.join(',').includes('Sign in') && order.join(',').includes('Forgot'), order.join(' → '));
  // Footer links on public pages
  await page.goto(BASE + '/privacy/', { waitUntil: 'networkidle' });
  const del = await page.getAttribute('footer a', 'href');
  await page.click('footer a'); await page.waitForLoadState('networkidle');
  rec('privacy: footer link opens the delete-account page', /delete-account/.test(page.url()), `${del} → ${page.url()}`);
  await browser.close();
  fs.writeFileSync(`${OUT}/results.json`, JSON.stringify(results, null, 2));
  const failed = results.filter((r) => !r.pass).length;
  console.log(`\n${results.length - failed} passed, ${failed} failed`);
})();
