// The signed-in owner console against a pretend server (every request is answered here, nothing leaves the machine).
// Checks who gets which page, and that totals stay right past the server's 1,000 rows per request.
const { chromium } = require('playwright');
const fs = require('fs');
const BASE = process.argv[2] || 'http://127.0.0.1:4179';
const API = 'http://127.0.0.1:54329';
let failed = 0, passed = 0;
const rec = (name, ok, d = '') => { ok ? passed++ : failed++; console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}${d ? '  (' + d + ')' : ''}`); };
const day = (n) => { const d = new Date(); d.setDate(d.getDate() - n); return d.toISOString().slice(0, 10); };
const lastMonth = () => { const d = new Date(); d.setDate(15); d.setMonth(d.getMonth() - 1); return d.toISOString(); };

const gym = { id: 'g1', name: 'QA Gym', referral_code: 'QAGYM1', upi_id: null, active: true };
const payments = [...Array(2500)].map((_, i) => ({ id: 'p' + String(i).padStart(5, '0'), paid_at: day(1) + 'T10:00:00Z', provider: 'google_play', plan: 'monthly',
  amount_inr: 100, store_fee_inr: 15, net_inr: 85, status: 'paid', is_test: false, verified: true, order_id: 'GPA.' + i, device_id: null, notes: i === 0 ? '=1+1' : null, gyms: { name: 'QA Gym' } }));
const commissions = [...Array(1500)].map((_, i) => ({ id: 'c' + String(i).padStart(5, '0'), gym_id: 'g1', amount_inr: 8.5, status: 'pending', is_test: false, created_at: lastMonth(), payments: { paid_at: lastMonth(), amount_inr: 100 } }));
const expenses = [{ id: 'e1', category: 'hosting', vendor: 'Supabase', description: null, amount_inr: 2350, spent_on: day(40), recurring: 'monthly' },
  { id: 'e2', category: 'domain', vendor: 'Registrar', description: null, amount_inr: 900, spent_on: day(40), recurring: 'yearly' }];
const portal = { gym: { name: 'QA Gym', code: 'QAGYM1', city: null }, plan: null, members: 7, pro_now: 2, revenue: 578, earned: 42.42, paid: 0, due: 42.42,
  monthly: [{ month: day(0).slice(0, 7), members: 7, payments: 1, earned: 42.42, paid: 0 }], recent_members: [{ joined: day(1), is_pro: true }], payouts: [] };
const config = [['payments.mode', 'play'], ['app.latest_version_code', 1], ['ai.enabled', true], ['ai.monthly_budget_inr', 1000], ['fx.usd_inr', 94], ['app.banner', null]]
  .map(([key, value]) => ({ key, value, description: null, is_public: true, updated_at: day(1) }));
const dash = { installs_total: 9, installs_new: 1, active_1d: 1, active_7d: 2, active_30d: 3, signed_in: 1, pro_now: 1, referred: 1, gyms_active: 1, revenue_gross: 250000, store_fees: 37500,
  revenue_net: 212500, payments_count: 2500, expenses: 0, ai_cost: 1234.5, ai_requests: 9000, ai_errors: 0, commissions: 0, commission_due: 12750, by_plan: {}, expenses_by_category: {}, daily: [] };

async function open(browser, who) {
  const ctx = await browser.newContext({ viewport: { width: 1280, height: 900 }, acceptDownloads: true });
  const writes = [], reads = [], tables = { payments, commissions, expenses, app_config: config, gyms: [gym], payouts: [], devices: [], gym_stats: [{ id: 'g1', name: 'QA Gym', commission_due_inr: 12750 }] };
  await ctx.route(API + '/**', async (route) => {
    const req = route.request(), url = new URL(req.url()), cors = { 'access-control-allow-origin': '*', 'access-control-allow-headers': '*', 'access-control-allow-methods': '*', 'access-control-expose-headers': '*' };
    const send = (body, status = 200, headers = {}) => route.fulfill({ status, headers: { ...cors, 'content-type': 'application/json', ...headers }, body: JSON.stringify(body) });
    if (req.method() === 'OPTIONS') return route.fulfill({ status: 204, headers: cors });
    if (url.pathname.startsWith('/auth/v1/token')) {
      const user = { id: 'u1', aud: 'authenticated', role: 'authenticated', email: who + '@example.test', app_metadata: {}, user_metadata: {}, created_at: day(9) };
      return send({ access_token: 'e30.' + Buffer.from(JSON.stringify({ sub: 'u1', exp: 4e9 })).toString('base64url') + '.x', token_type: 'bearer', expires_in: 3600, expires_at: 4e9, refresh_token: 'r', user });
    }
    if (url.pathname.startsWith('/rest/v1/rpc/')) {
      const fn = url.pathname.split('/').pop(); reads.push('rpc ' + fn);
      return send({ claim_first_admin: who === 'owner', gym_portal: who === 'gym' ? portal : null, admin_dashboard: dash, admin_ai_summary: { by_feature: [], by_model: [], top_devices: [], today_total: 0, month_cost_inr: 0 } }[fn] ?? null);
    }
    const table = url.pathname.split('/').pop();
    if (req.method() !== 'GET' && req.method() !== 'HEAD') {
      const body = req.postDataJSON?.(); writes.push({ method: req.method(), table, body, url: url.search });
      if (table === 'app_config') for (const r of [].concat(body)) { const c = config.find((x) => x.key === r.key); c ? c.value = r.value : config.push({ description: null, is_public: false, updated_at: day(0), ...r }); }
      return send(table === 'payouts' ? { id: 'po1' } : [], 201);
    }
    reads.push(table);
    let rows = tables[table] ?? [];
    const offset = Number(url.searchParams.get('offset') ?? 0), limit = Math.min(1000, Number(url.searchParams.get('limit') ?? 1000)); // like Supabase: never more than 1,000
    const total = rows.length; rows = rows.slice(offset, offset + limit);
    return send(rows, 200, { 'content-range': `0-${rows.length}/${total}` });
  });
  const page = await ctx.newPage(); const errors = []; page.on('pageerror', (e) => errors.push(String(e)));
  await page.goto(BASE + '/', { waitUntil: 'networkidle' });
  await page.fill('input[type=email]', who + '@example.test'); await page.fill('input[type=password]', 'pretend'); await page.getByRole('button', { name: 'Sign in' }).click();
  await page.waitForTimeout(1500);
  return { page, writes, reads, errors, text: () => page.innerText('body') };
}
const go = async (s, hash) => { await s.page.goto(BASE + '/#/' + hash); await s.page.waitForTimeout(900); return s.text(); };

(async () => {
  const browser = await chromium.launch();
  const stranger = await open(browser, 'stranger');
  let t = await go(stranger, 'income');
  rec('a normal user gets no owner page, even by its address', !/Money in|Needs your attention|Customers paid/.test(t) && !stranger.reads.includes('payments'), t.replace(/\s+/g, ' ').slice(0, 90));
  const g = await open(browser, 'gym');
  t = await go(g, 'installs');
  rec('a gym login gets only its portal, even at an owner address', /QAGYM1/.test(t) && /42\.42/.test(t) && !g.reads.includes('device_overview') && !/@(?!example)/.test(t));

  const o = await open(browser, 'owner');
  t = await go(o, 'dashboard');
  rec('home reminds about the monthly bill that is due, not the yearly one', /repeating bill is due: Supabase/.test(t) && !/Registrar/.test(t));
  rec('home agrees with the Money in page', /2,12,500/.test(t));
  t = await go(o, 'income');
  rec('income adds up all 2,500 payments', /2,50,000/.test(t) && /2500 payments/.test(t));
  const [dl] = await Promise.all([o.page.waitForEvent('download'), o.page.getByRole('button', { name: 'Export CSV' }).click()]);
  const csv = fs.readFileSync(await dl.path(), 'utf8').split('\n');
  const col = csv[0].split(',').indexOf('amount_inr');
  rec('the income file holds the same payments and total', csv.length === 2501 && csv.slice(1).reduce((a, r) => a + Number(r.split(',')[col]), 0) === 250000);
  rec('text that looks like a formula is exported as plain text', csv[1].includes("'=1+1"));
  t = await go(o, 'expenses');
  rec('money out takes the AI cost from the server total', /1,234\.50/.test(t));
  const [dx] = await Promise.all([o.page.waitForEvent('download'), o.page.getByRole('button', { name: 'Export CSV' }).click()]);
  rec('the expense file matches the page', fs.readFileSync(await dx.path(), 'utf8').split('\n').length === 3);
  t = await go(o, 'payouts');
  rec('a gym with 1,500 payments is owed the full amount', /12,750/.test(t));
  await o.page.getByRole('button', { name: /^Pay/ }).first().click(); await o.page.waitForTimeout(300);
  await o.page.getByPlaceholder(/4123/).fill('UTR-QA'); await o.page.getByRole('button', { name: /Mark .* as paid/ }).click(); await o.page.waitForTimeout(1500);
  const marked = o.writes.filter((w) => w.table === 'commissions' && w.method === 'PATCH').reduce((a, w) => a + (decodeURIComponent(w.url).match(/c\d{5}/g) ?? []).length, 0);
  const po = o.writes.find((w) => w.table === 'payouts');
  rec('paying records the reference and marks every commission of the month', marked === 1500 && po?.body.reference === 'UTR-QA' && Number(po.body.amount_inr) === 12750, `${marked} marked`);
  for (const p of ['gyms', 'installs', 'commissions', 'plans', 'ai', 'usage', 'issues', 'crashes', 'refunds', 'logs', 'settings', 'gym/g1']) await go(o, p);
  rec('every owner page opens without an error', o.errors.length === 0, o.errors.slice(0, 2).join(' | '));
  await browser.close();
  console.log(`\n${passed} passed, ${failed} failed`); process.exit(failed ? 1 : 0);
})();
