(() => {
  'use strict';

  /* ------------------------------------------------------------------ helpers */
  const $ = (sel, el = document) => el.querySelector(sel);
  const $$ = (sel, el = document) => [...el.querySelectorAll(sel)];
  const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const money0 = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 });
  const money2 = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', minimumFractionDigits: 2, maximumFractionDigits: 2 });
  const inr = (n) => money0.format(Number(n || 0));
  const inr2 = (n) => money2.format(Number(n || 0));
  const todayStr = () => new Date().toLocaleDateString('sv-SE'); // YYYY-MM-DD in the user's timezone
  const thisMonth = () => todayStr().slice(0, 7);
  const fmtDate = (d) => new Date(d + 'T00:00:00').toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' });
  const fmtShort = (d) => new Date(d + 'T00:00:00').toLocaleDateString('en-IN', { day: 'numeric', month: 'short' });
  const monthLabel = (ym) => new Date(ym + '-01T00:00:00').toLocaleDateString('en-IN', { month: 'short', year: 'numeric' });
const monthShort = (ym) => new Date(ym + '-01T00:00:00').toLocaleDateString('en-IN', { month: 'short' });
  const PALETTE = ['#4f46e5', '#0ea5e9', '#10b981', '#f59e0b', '#ef4444', '#8b5cf6', '#ec4899', '#14b8a6', '#f97316', '#64748b', '#84cc16', '#06b6d4'];

  const state = {
    token: localStorage.getItem('rw_token'),
    user: safeParse(localStorage.getItem('rw_user')),
    month: thisMonth(),
    cats: [],
    charts: [],
    seq: 0,
  };
  function safeParse(s) { try { return JSON.parse(s); } catch { return null; } }

  /* ---------------------------------------------------------------------- api */
  async function api(path, { method = 'GET', body } = {}) {
    const isForm = typeof FormData !== 'undefined' && body instanceof FormData;
    const headers = isForm ? {} : { 'Content-Type': 'application/json' }; // the browser sets the multipart boundary
    if (state.token) headers.Authorization = 'Bearer ' + state.token;
    let res;
    try {
      res = await fetch('/api' + path, { method, headers, body: body ? (isForm ? body : JSON.stringify(body)) : undefined });
    } catch {
      throw new Error('Cannot reach the server. Check your connection.');
    }
    if (res.status === 401 && state.token) { logout(); throw new Error('Your session expired. Please sign in again.'); }
    if (!res.ok) {
      let msg = 'Something went wrong. Please try again.';
      try { msg = (await res.json()).error || msg; } catch { /* ignore */ }
      throw new Error(msg);
    }
    return res.status === 204 ? null : res.json();
  }

  let toastTimer;
  function toast(msg) {
    const t = $('#toast');
    t.textContent = msg; t.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { t.hidden = true; }, 3200);
  }

  /* ----------------------------------------------------------------- icons */
  const ICONS = {
    dashboard: '<rect x="3" y="3" width="7" height="9"/><rect x="14" y="3" width="7" height="5"/><rect x="14" y="12" width="7" height="9"/><rect x="3" y="16" width="7" height="5"/>',
    transactions: '<line x1="8" y1="6" x2="21" y2="6"/><line x1="8" y1="12" x2="21" y2="12"/><line x1="8" y1="18" x2="21" y2="18"/><line x1="3" y1="6" x2="3.01" y2="6"/><line x1="3" y1="12" x2="3.01" y2="12"/><line x1="3" y1="18" x2="3.01" y2="18"/>',
    budgets: '<path d="M21.21 15.89A10 10 0 1 1 8 2.83"/><path d="M22 12A10 10 0 0 0 12 2v10z"/>',
    goals: '<circle cx="12" cy="12" r="10"/><circle cx="12" cy="12" r="6"/><circle cx="12" cy="12" r="2"/>',
    subscriptions: '<polyline points="17 1 21 5 17 9"/><path d="M3 11V9a4 4 0 0 1 4-4h14"/><polyline points="7 23 3 19 7 15"/><path d="M21 13v2a4 4 0 0 1-4 4H3"/>',
    insights: '<polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"/>',
  };
  const icon = (name) => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ICONS[name]}</svg>`;

  /* ----------------------------------------------------------------- routes */
  const ROUTES = {
    dashboard: { title: 'Dashboard', label: 'Home', month: true, fn: viewDashboard },
    transactions: { title: 'Transactions', label: 'Activity', month: true, fn: viewTransactions },
    budgets: { title: 'Budgets', label: 'Budgets', month: true, fn: viewBudgets },
    goals: { title: 'Savings goals', label: 'Goals', month: false, fn: viewGoals },
    subscriptions: { title: 'Subscriptions', label: 'Subs', month: false, fn: viewSubscriptions },
    insights: { title: 'AI insights', label: 'Insights', month: false, fn: viewInsights },
  };

  function buildNav() {
    const links = Object.entries(ROUTES).map(([key, r]) =>
      `<a href="#/${key}" data-route="${key}">${icon(key)}<span>${esc(r.label === 'Home' ? 'Dashboard' : r.title)}</span></a>`).join('');
    $('#nav').innerHTML = links;
    $('#bottom-nav').innerHTML = Object.entries(ROUTES).map(([key, r]) =>
      `<a href="#/${key}" data-route="${key}">${icon(key)}<span>${esc(r.label)}</span></a>`).join('');
  }

  async function render() {
    if (!state.token) return;
    const key = (location.hash.replace(/^#\//, '') || 'dashboard');
    const route = ROUTES[key] || ROUTES.dashboard;
    const routeKey = ROUTES[key] ? key : 'dashboard';
    $$('[data-route]').forEach((a) => {
      const on = a.dataset.route === routeKey;
      a.classList.toggle('active', on);
      if (on) a.setAttribute('aria-current', 'page'); else a.removeAttribute('aria-current');
    });
    $('#page-title').textContent = route.title;
    $('#month-wrap').hidden = !route.month;
    $('#month').value = state.month;
    document.title = route.title + ' - RupeeWise';

    const mine = ++state.seq;
    destroyCharts();
    const view = $('#view');
    view.innerHTML = '<div class="grid cols-4"><div class="skeleton"></div><div class="skeleton"></div><div class="skeleton"></div><div class="skeleton"></div></div>';
    try {
      await ensureCategories();
      const html = await route.fn(mine);
      if (mine !== state.seq) return; // a newer navigation superseded this one
      if (typeof html === 'string') view.innerHTML = html;
      if (route.after) route.after();
    } catch (e) {
      if (mine !== state.seq || !state.token) return;
      view.innerHTML = `<div class="card empty"><h3>Could not load this page</h3><p>${esc(e.message)}</p><button class="btn primary" id="retry">Try again</button></div>`;
      $('#retry').onclick = render;
    }
  }

  async function ensureCategories() {
    if (!state.cats.length) state.cats = await api('/meta/categories');
  }
  const catLabel = (code) => (state.cats.find((c) => c.code === code) || {}).label || code;

  function destroyCharts() { state.charts.forEach((c) => c.destroy()); state.charts = []; }

  /* ------------------------------------------------------------------ modal */
  function modal(title, bodyHtml, { onSubmit, submitLabel = 'Save', onOpen } = {}) {
    const dlg = $('#modal');
    dlg.classList.remove('wide');
    dlg.innerHTML = `<form class="modal-card" novalidate>
      <header><h3>${esc(title)}</h3><button type="button" class="icon-btn" data-close aria-label="Close">✕</button></header>
      <div class="modal-body">${bodyHtml}</div>
      <p class="form-error" hidden></p>
      <footer><button type="button" class="btn ghost" data-close>Cancel</button><button class="btn primary" type="submit">${esc(submitLabel)}</button></footer>
    </form>`;
    const form = dlg.firstElementChild;
    $$('[data-close]', dlg).forEach((b) => b.addEventListener('click', () => dlg.close()));
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const err = $('.form-error', form);
      err.hidden = true;
      if (!form.reportValidity()) return;
      const btn = $('button[type=submit]', form);
      btn.disabled = true;
      try {
        await onSubmit(new FormData(form));
        dlg.close();
        await render();
      } catch (ex) {
        err.textContent = ex.message; err.hidden = false;
      } finally { btn.disabled = false; }
    });
    dlg.showModal();
    if (onOpen) onOpen(form);
    const first = $('input:not([type=radio]):not([type=hidden]), select', form);
    if (first) first.focus();
    return form;
  }

  function confirmDialog(title, message, onYes, label = 'Delete') {
    modal(title, `<p>${esc(message)}</p>`, { submitLabel: label, onSubmit: onYes });
  }

  const optionList = (items, selected) => items.map((i) =>
    `<option value="${esc(i.value)}"${String(i.value) === String(selected) ? ' selected' : ''}>${esc(i.label)}</option>`).join('');
  const expenseCats = () => state.cats.filter((c) => !c.income);
  const incomeCats = () => state.cats.filter((c) => c.income);

  /* -------------------------------------------------------------- dashboard */
  async function viewDashboard() {
    const [d, ins] = await Promise.all([api('/dashboard?month=' + state.month), api('/insights')]);
    const noData = Number(d.income) === 0 && Number(d.expense) === 0 && d.recent.length === 0;
    const first = (state.user?.name || '').split(' ')[0];
    const route = ROUTES.dashboard;

    if (noData) {
      route.after = null;
      return `<div class="card empty">
        <h3>Welcome${first ? ', ' + esc(first) : ''}! Let's get started</h3>
        <p>No transactions for ${esc(monthLabel(state.month))} yet. Add your first one, or load realistic sample data to explore everything.</p>
        <button class="btn primary" data-action="import-stmt">Import bank statement (PDF)</button>
        <button class="btn" data-action="add-txn">Add a transaction</button>
        <button class="btn" data-action="seed">Load sample data</button>
      </div>`;
    }

    const h = d.health;
    const ringColor = h.score >= 80 ? 'var(--green)' : h.score >= 60 ? 'var(--primary)' : h.score >= 40 ? 'var(--amber)' : 'var(--red)';
    const C = 2 * Math.PI * 52;
    const savedCls = Number(d.savings) >= 0 ? 'pos' : 'neg';

    route.after = () => drawDashboardCharts(d);
    return `
    <div class="stack">
      <div class="grid cols-4">
        <div class="card kpi"><div class="label">Income</div><div class="value">${inr(d.income)}</div><div class="sub">${esc(monthLabel(d.month))}</div></div>
        <div class="card kpi"><div class="label">Expenses</div><div class="value">${inr(d.expense)}</div><div class="sub">${esc(monthLabel(d.month))}</div></div>
        <div class="card kpi"><div class="label">Savings</div><div class="value ${savedCls}">${inr(d.savings)}</div><div class="sub">${d.savingsRatePercent}% of income</div></div>
        <div class="card kpi"><div class="label">Subscriptions</div><div class="value">${inr(d.monthlySubscriptionCost)}</div><div class="sub">per month</div></div>
      </div>

      <div class="grid cols-2">
        <div class="card">
          <h2>Financial health</h2>
          <div class="health">
            <div class="ring" role="img" aria-label="Health score ${h.score} out of 100, ${esc(h.label)}">
              <svg width="124" height="124" viewBox="0 0 124 124"><circle cx="62" cy="62" r="52" fill="none" stroke="var(--surface-2)" stroke-width="12"/>
                <circle cx="62" cy="62" r="52" fill="none" stroke="${ringColor}" stroke-width="12" stroke-linecap="round" stroke-dasharray="${C.toFixed(1)}" stroke-dashoffset="${(C * (1 - h.score / 100)).toFixed(1)}"/></svg>
              <div class="score"><b>${h.score}</b><span>${esc(h.label)}</span></div>
            </div>
            <div class="factors">${h.factors.map((f) => `
              <div class="factor"><div class="top"><span>${esc(f.name)}</span><span class="num">${f.points}/${f.max}</span></div>
              <div class="progress ${f.points / f.max >= .75 ? 'ok' : f.points / f.max >= .4 ? 'warn' : 'bad'}"><span style="width:${Math.round((f.points / f.max) * 100)}%"></span></div>
              <div class="tip">${esc(f.tip)}</div></div>`).join('')}</div>
          </div>
        </div>

        <div class="card">
          <h2>AI insights <a href="#/insights">View all</a></h2>
          <div class="stack">${ins.slice(0, 3).map(insightHtml).join('') || '<p class="muted">No insights yet.</p>'}</div>
        </div>
      </div>

      <div class="grid cols-2">
        <div class="card"><h2>Spending by category</h2><div class="chart-box"><canvas id="ch-cat" aria-label="Spending by category"></canvas></div></div>
        <div class="card"><h2>Income vs expenses (6 months)</h2><div class="chart-box"><canvas id="ch-trend" aria-label="Income versus expenses"></canvas></div></div>
      </div>

      <div class="grid cols-2">
        <div class="card">
          <h2>Budgets <a href="#/budgets">Manage</a></h2>
          ${d.budgets.length ? d.budgets.slice(0, 5).map(budgetRow).join('') : '<p class="muted">Set monthly budgets to get alerts before you overspend.</p>'}
        </div>
        <div class="card">
          <h2>Recent transactions <a href="#/transactions">See all</a></h2>
          <div class="list">${d.recent.map(txnRow).join('') || '<p class="muted">Nothing yet this month.</p>'}</div>
        </div>
      </div>
    </div>`;
  }

  function chartDefaults() {
    const css = getComputedStyle(document.documentElement);
    window.Chart.defaults.color = css.getPropertyValue('--muted').trim() || '#6b7088';
    window.Chart.defaults.font.family = getComputedStyle(document.body).fontFamily;
    return css;
  }

  function drawDashboardCharts(d) {
    if (typeof window.Chart === 'undefined') {
      $$('.chart-box').forEach((b) => { b.innerHTML = '<div class="chart-fallback">Charts could not be loaded (check your internet connection).</div>'; });
      return;
    }
    const css = chartDefaults();
    const grid = css.getPropertyValue('--border').trim();
    if (d.categoryBreakdown.length) {
      state.charts.push(new window.Chart($('#ch-cat'), {
        type: 'doughnut',
        data: { labels: d.categoryBreakdown.map((c) => c.label), datasets: [{ data: d.categoryBreakdown.map((c) => Number(c.amount)), backgroundColor: PALETTE, borderWidth: 0 }] },
        options: {
          maintainAspectRatio: false, cutout: '62%',
          plugins: { legend: { position: window.innerWidth < 640 ? 'bottom' : 'right', labels: { boxWidth: 12 } }, tooltip: { callbacks: { label: (c) => ` ${c.label}: ${inr(c.parsed)}` } } },
        },
      }));
    } else {
      $('#ch-cat').parentElement.innerHTML = '<div class="chart-fallback">No expenses this month.</div>';
    }
    state.charts.push(new window.Chart($('#ch-trend'), {
      type: 'bar',
      data: {
        labels: d.trend.map((t) => monthShort(t.month)),
        datasets: [
          { label: 'Income', data: d.trend.map((t) => Number(t.income)), backgroundColor: '#10b981', borderRadius: 6 },
          { label: 'Expenses', data: d.trend.map((t) => Number(t.expense)), backgroundColor: '#6366f1', borderRadius: 6 },
        ],
      },
      options: {
        maintainAspectRatio: false,
        scales: { y: { beginAtZero: true, grid: { color: grid }, ticks: { callback: (v) => '₹' + (v >= 1000 ? v / 1000 + 'k' : v) } }, x: { grid: { display: false } } },
        plugins: { legend: { position: 'bottom', labels: { boxWidth: 12 } }, tooltip: { callbacks: { label: (c) => ` ${c.dataset.label}: ${inr(c.parsed.y)}` } } },
      },
    }));
  }

  function insightHtml(i) {
    const sym = { warning: '!', tip: '★', info: 'i', success: '✓' }[i.severity] || 'i';
    return `<div class="insight ${esc(i.severity)}"><div class="ico" aria-hidden="true">${sym}</div><div><h3>${esc(i.title)}</h3><p>${esc(i.message)}</p></div></div>`;
  }

  function budgetRow(b) {
    const cls = b.percent > 100 ? 'bad' : b.percent >= 80 ? 'warn' : 'ok';
    return `<div class="factor" style="margin-bottom:12px">
      <div class="top"><span>${esc(b.categoryLabel)}</span><span class="num">${inr(b.spent)} / ${inr(b.limit)}</span></div>
      <div class="progress ${cls}"><span style="width:${Math.min(b.percent, 100)}%"></span></div>
      <div class="tip">${b.percent > 100 ? `Over by ${inr(-b.remaining)}` : `${inr(b.remaining)} left`} · ${b.percent}% used</div></div>`;
  }

  function txnRow(t, withActions = false) {
    const income = t.type === 'INCOME';
    return `<div class="item">
      <div class="dot ${income ? 'income' : ''}" aria-hidden="true">${esc((t.categoryLabel || '?').charAt(0))}</div>
      <div class="grow"><div class="title">${esc(t.description || t.categoryLabel)}</div>
        <div class="meta">${esc(t.categoryLabel)} · ${esc(fmtShort(t.date))}${t.paymentMode ? ' · ' + esc(t.paymentMode.replace('_', ' ')) : ''}</div></div>
      <div class="amt ${income ? 'pos' : ''}">${income ? '+' : '-'}${inr2(t.amount)}</div>
      ${withActions ? `<div class="actions">
        <button class="icon-btn" data-action="edit-txn" data-id="${t.id}" aria-label="Edit">✎</button>
        <button class="icon-btn" data-action="del-txn" data-id="${t.id}" aria-label="Delete">🗑</button></div>` : ''}
    </div>`;
  }

  /* ----------------------------------------------------------- transactions */
  let txFilter = { type: '', category: '', q: '' };
  let txCache = [];
  let refocusSearch = false;

  async function viewTransactions() {
    const p = new URLSearchParams({ month: state.month });
    if (txFilter.type) p.set('type', txFilter.type);
    if (txFilter.category) p.set('category', txFilter.category);
    if (txFilter.q) p.set('q', txFilter.q);
    txCache = await api('/transactions?' + p);
    const inc = txCache.filter((t) => t.type === 'INCOME').reduce((s, t) => s + Number(t.amount), 0);
    const exp = txCache.filter((t) => t.type === 'EXPENSE').reduce((s, t) => s + Number(t.amount), 0);
    ROUTES.transactions.after = () => {
      const q = $('#f-q');
      q.addEventListener('input', debounce(() => { txFilter.q = q.value.trim(); refocusSearch = true; render(); }, 350));
      if (refocusSearch) { refocusSearch = false; q.focus(); q.setSelectionRange(q.value.length, q.value.length); }
    };
    return `
    <div class="toolbar">
      <input id="f-q" type="search" placeholder="Search description" value="${esc(txFilter.q)}" aria-label="Search">
      <select id="f-type" aria-label="Type"><option value="">All types</option>${optionList([{ value: 'INCOME', label: 'Income' }, { value: 'EXPENSE', label: 'Expense' }], txFilter.type)}</select>
      <select id="f-cat" aria-label="Category"><option value="">All categories</option>${optionList(state.cats.map((c) => ({ value: c.code, label: c.label })), txFilter.category)}</select>
      <div class="btn-group">
        <button class="btn" data-action="import-stmt">⬆ Import statement</button>
        <button class="btn primary" data-action="add-txn">+ Add transaction</button>
      </div>
    </div>
    <div class="card">
      <h2><span>${txCache.length} transaction${txCache.length === 1 ? '' : 's'}</span>
        <span class="num"><span class="pos">+${inr(inc)}</span> &nbsp; <span class="neg">-${inr(exp)}</span></span></h2>
      <div class="list">${txCache.map((t) => txnRow(t, true)).join('') || '<div class="empty"><h3>No transactions found</h3><p>Try a different month or filter, or add a new transaction.</p></div>'}</div>
    </div>`;
  }

  function txnForm(existing) {
    const t = existing || { type: 'EXPENSE', date: todayStr(), paymentMode: 'UPI' };
    const body = `
      <div class="segmented" role="radiogroup" aria-label="Type">
        <label><input type="radio" name="type" value="EXPENSE" ${t.type === 'EXPENSE' ? 'checked' : ''}> Expense</label>
        <label><input type="radio" name="type" value="INCOME" ${t.type === 'INCOME' ? 'checked' : ''}> Income</label>
      </div>
      <label class="field">Amount (₹)<input name="amount" type="number" inputmode="decimal" step="0.01" min="0.01" max="999999999999.99" required value="${esc(t.amount ?? '')}" placeholder="0.00"></label>
      <label class="field">Description<input name="description" maxlength="255" value="${esc(t.description ?? '')}" placeholder="e.g. Swiggy dinner, Salary, Jio recharge" autocomplete="off">
        <span class="hint muted" id="cat-hint">The category is detected automatically from the description.</span></label>
      <div class="field-row">
        <label class="field">Category<select name="category" id="f-category"></select></label>
        <label class="field">Date<input name="date" type="date" required value="${esc(t.date)}"></label>
      </div>
      <label class="field">Paid via<select name="paymentMode">${optionList(['UPI', 'CARD', 'CASH', 'NET_BANKING', 'AUTO_DEBIT', 'OTHER'].map((v) => ({ value: v, label: v.replace('_', ' ') })), t.paymentMode || 'UPI')}</select></label>`;

    modal(existing ? 'Edit transaction' : 'Add transaction', body, {
      submitLabel: existing ? 'Save changes' : 'Add',
      onSubmit: async (fd) => {
        const payload = {
          type: fd.get('type'), amount: fd.get('amount'), category: fd.get('category') || null,
          description: fd.get('description') || null, date: fd.get('date'), paymentMode: fd.get('paymentMode'),
        };
        payload.amount = Number(payload.amount);
        if (existing) await api('/transactions/' + existing.id, { method: 'PUT', body: payload });
        else await api('/transactions', { method: 'POST', body: payload });
        toast(existing ? 'Transaction updated' : 'Transaction added');
      },
      onOpen: (form) => {
        const sel = $('#f-category', form);
        const fillCategories = () => {
          const type = form.elements.type.value;
          const list = type === 'INCOME' ? incomeCats() : expenseCats();
          const keep = existing && existing.type === type ? existing.category : '';
          sel.innerHTML = '<option value="">Auto-detect</option>' + optionList(list.map((c) => ({ value: c.code, label: c.label })), keep);
        };
        fillCategories();
        $$('input[name=type]', form).forEach((r) => r.addEventListener('change', fillCategories));
        const desc = form.elements.description;
        desc.addEventListener('blur', async () => {
          if (!desc.value.trim() || sel.value) return;
          try {
            const r = await api('/transactions/suggest-category?' + new URLSearchParams({ description: desc.value, type: form.elements.type.value }));
            $('#cat-hint', form).textContent = 'Smart category: ' + r.label;
          } catch { /* hint only */ }
        });
      },
    });
  }

  /* ------------------------------------------------------- statement import */
  // Two steps: upload the PDF and review what was found, then import only the rows the user confirms.
  function statementImport() {
    const dlg = $('#modal');
    dlg.classList.add('wide');
    dlg.innerHTML = `<form class="modal-card" novalidate>
      <header><h3>Import bank statement</h3><button type="button" class="icon-btn" data-close aria-label="Close">✕</button></header>
      <div class="modal-body">
        <p class="muted" style="margin-bottom:14px">Upload a statement PDF downloaded from your bank's app or website (savings account or credit card).
          You will review every transaction before anything is saved.</p>
        <label class="field">Statement PDF (max 10 MB)<input type="file" name="file" accept="application/pdf,.pdf" required></label>
        <label class="field">PDF password (only if the file is protected)<input type="password" name="password" autocomplete="off" placeholder="Often your date of birth or customer ID"></label>
        <span class="hint muted">The file is read in memory and is not stored. The password is used once and never saved.</span>
      </div>
      <p class="form-error" hidden></p>
      <footer><button type="button" class="btn ghost" data-close>Cancel</button><button class="btn primary" type="submit">Read statement</button></footer>
    </form>`;
    const form = dlg.firstElementChild;
    $$('[data-close]', dlg).forEach((b) => b.addEventListener('click', () => dlg.close()));
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const err = $('.form-error', form); err.hidden = true;
      const file = form.elements.file.files[0];
      if (!file) { err.textContent = 'Please choose a PDF file.'; err.hidden = false; return; }
      if (file.size > 10 * 1024 * 1024) { err.textContent = 'That file is larger than 10 MB.'; err.hidden = false; return; }
      const btn = $('button[type=submit]', form);
      btn.disabled = true; btn.textContent = 'Reading…';
      try {
        const fd = new FormData();
        fd.append('file', file);
        if (form.elements.password.value) fd.append('password', form.elements.password.value);
        const preview = await api('/statements/parse', { method: 'POST', body: fd });
        statementReview(preview);
      } catch (ex) {
        err.textContent = ex.message; err.hidden = false;
        btn.disabled = false; btn.textContent = 'Read statement';
      }
    });
    dlg.showModal();
  }

  function statementReview(p) {
    const dlg = $('#modal');
    const rows = p.rows;
    const rowHtml = (r, i) => {
      const income = r.type === 'INCOME';
      const cats = (income ? incomeCats() : expenseCats()).map((c) => ({ value: c.code, label: c.label }));
      return `<div class="rv-row">
        <input type="checkbox" data-i="${i}" ${r.duplicate ? '' : 'checked'} aria-label="Include ${esc(r.description)}">
        <div class="grow"><div class="title" title="${esc(r.description)}">${esc(r.description)}</div>
          <div class="meta">${esc(fmtShort(r.date))}${r.duplicate ? ' · <span class="badge amber">Already added?</span>' : ''}</div></div>
        <select data-cat="${i}" aria-label="Category">${optionList(cats, r.category)}</select>
        <div class="amt ${income ? 'pos' : ''}">${income ? '+' : '-'}${inr2(r.amount)}</div>
      </div>`;
    };
    dlg.innerHTML = `<form class="modal-card" novalidate>
      <header><h3>Review ${p.rowCount} transaction${p.rowCount === 1 ? '' : 's'}</h3><button type="button" class="icon-btn" data-close aria-label="Close">✕</button></header>
      <div class="modal-body">
        <p class="muted" style="margin-bottom:10px"><span class="pos">+${inr(p.totalIn)} in</span> &nbsp; <span class="neg">-${inr(p.totalOut)} out</span>
          ${p.duplicateCount ? `&nbsp; · &nbsp;${p.duplicateCount} look like transactions you already have (unticked)` : ''}</p>
        <p class="hint muted" style="margin:0 0 10px">Check the money in/out direction and categories. Statement layouts vary between banks, so please glance over the list.</p>
        <label class="rv-all"><input type="checkbox" id="rv-all" ${p.rowCount - p.duplicateCount === p.rowCount ? 'checked' : ''}> Select all</label>
        <div class="rv-list">${rows.map(rowHtml).join('')}</div>
      </div>
      <p class="form-error" hidden></p>
      <footer><button type="button" class="btn ghost" data-close>Cancel</button><button class="btn primary" type="submit" id="rv-submit"></button></footer>
    </form>`;
    const form = dlg.firstElementChild;
    $$('[data-close]', dlg).forEach((b) => b.addEventListener('click', () => dlg.close()));
    const boxes = () => $$('input[data-i]', form);
    const submit = $('#rv-submit', form);
    const refresh = () => {
      const n = boxes().filter((b) => b.checked).length;
      submit.textContent = n ? `Import ${n} transaction${n === 1 ? '' : 's'}` : 'Nothing selected';
      submit.disabled = n === 0;
      $('#rv-all', form).checked = n === rows.length;
    };
    form.addEventListener('change', (e) => {
      if (e.target.id === 'rv-all') boxes().forEach((b) => { b.checked = e.target.checked; });
      refresh();
    });
    refresh();
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const err = $('.form-error', form); err.hidden = true;
      const items = boxes().filter((b) => b.checked).map((b) => {
        const i = Number(b.dataset.i); const r = rows[i];
        return { date: r.date, description: r.description, amount: r.amount, type: r.type,
          category: $(`select[data-cat="${i}"]`, form).value || null, paymentMode: r.paymentMode };
      });
      submit.disabled = true; submit.textContent = 'Importing…';
      try {
        const res = await api('/statements/import', { method: 'POST', body: { items } });
        dlg.close();
        toast(`Imported ${res.imported} transaction${res.imported === 1 ? '' : 's'}`);
        await render();
      } catch (ex) {
        err.textContent = ex.message; err.hidden = false; refresh();
      }
    });
  }

  /* ---------------------------------------------------------------- budgets */
  async function viewBudgets() {
    const list = await api('/budgets?month=' + state.month);
    ROUTES.budgets.after = null;
    return `
    <div class="page-head"><p class="muted">Monthly spending limits per category for ${esc(monthLabel(state.month))}.</p>
      <button class="btn primary" data-action="add-budget">+ Set budget</button></div>
    <div class="grid cols-3">${list.map((b) => `
      <div class="card">
        <h2><span>${esc(b.categoryLabel)}</span><span class="badge ${b.percent > 100 ? 'red' : b.percent >= 80 ? 'amber' : 'green'}">${b.percent}%</span></h2>
        <div class="big num" style="font-size:20px;font-weight:800">${inr(b.spent)} <span class="muted" style="font-size:14px;font-weight:500">of ${inr(b.limit)}</span></div>
        <div class="progress ${b.percent > 100 ? 'bad' : b.percent >= 80 ? 'warn' : 'ok'}"><span style="width:${Math.min(b.percent, 100)}%"></span></div>
        <div class="muted" style="font-size:13px">${b.percent > 100 ? `Over budget by ${inr(-b.remaining)}` : `${inr(b.remaining)} remaining`}</div>
        <div class="goal"><div class="btns">
          <button class="btn sm" data-action="edit-budget" data-cat="${esc(b.category)}" data-limit="${esc(b.limit)}">Edit</button>
          <button class="btn sm danger" data-action="del-budget" data-id="${b.id}">Remove</button></div></div>
      </div>`).join('') || '<div class="card empty" style="grid-column:1/-1"><h3>No budgets yet</h3><p>Set a limit for categories like Food or Shopping and get alerted before you overspend.</p></div>'}
    </div>`;
  }

  function budgetForm(cat, limit) {
    const body = `
      <label class="field">Category<select name="category" ${cat ? 'disabled' : ''}>${optionList(expenseCats().map((c) => ({ value: c.code, label: c.label })), cat)}</select></label>
      <label class="field">Monthly limit (₹)<input name="monthlyLimit" type="number" inputmode="decimal" min="1" step="1" required value="${esc(limit ?? '')}" placeholder="e.g. 5000"></label>`;
    modal(cat ? 'Edit budget' : 'Set budget', body, {
      onSubmit: async (fd) => {
        await api('/budgets', { method: 'PUT', body: { category: cat || fd.get('category'), monthlyLimit: Number(fd.get('monthlyLimit')) } });
        toast('Budget saved');
      },
    });
  }

  /* ------------------------------------------------------------------ goals */
  async function viewGoals() {
    const goals = await api('/goals');
    ROUTES.goals.after = null;
    return `
    <div class="page-head"><p class="muted">Save towards what matters: an emergency fund, a trip, a gadget.</p>
      <button class="btn primary" data-action="add-goal">+ New goal</button></div>
    <div class="grid cols-3">${goals.map((g) => `
      <div class="card goal">
        <h2><span>${esc(g.name)}</span><span class="badge ${g.percent >= 100 ? 'green' : ''}">${g.percent}%</span></h2>
        <div class="big num">${inr(g.savedAmount)} <span class="muted" style="font-size:14px;font-weight:500">of ${inr(g.targetAmount)}</span></div>
        <div class="progress ok"><span style="width:${g.percent}%"></span></div>
        <div class="row"><span>${g.targetDate ? 'Target ' + esc(fmtDate(g.targetDate)) : 'No target date'}</span>
          <span>${g.monthlyNeeded ? 'Save ' + inr(g.monthlyNeeded) + '/mo' : g.percent >= 100 ? 'Goal reached 🎉' : ''}</span></div>
        <div class="btns">
          <button class="btn sm primary" data-action="contribute" data-id="${g.id}">+ Add money</button>
          <button class="btn sm" data-action="edit-goal" data-id="${g.id}">Edit</button>
          <button class="btn sm danger" data-action="del-goal" data-id="${g.id}" data-name="${esc(g.name)}">Delete</button>
        </div>
      </div>`).join('') || '<div class="card empty" style="grid-column:1/-1"><h3>No goals yet</h3><p>Create your first savings goal to track progress and see how much to set aside every month.</p></div>'}
    </div>`;
  }

  let goalsCache = [];
  async function goalForm(id) {
    if (!goalsCache.length || id) goalsCache = await api('/goals');
    const g = id ? goalsCache.find((x) => String(x.id) === String(id)) : null;
    const body = `
      <label class="field">Goal name<input name="name" required maxlength="100" value="${esc(g?.name ?? '')}" placeholder="e.g. Emergency fund"></label>
      <div class="field-row">
        <label class="field">Target (₹)<input name="targetAmount" type="number" inputmode="decimal" min="1" step="1" required value="${esc(g?.targetAmount ?? '')}"></label>
        <label class="field">Saved so far (₹)<input name="savedAmount" type="number" inputmode="decimal" min="0" step="1" value="${esc(g?.savedAmount ?? 0)}"></label>
      </div>
      <label class="field">Target date (optional)<input name="targetDate" type="date" value="${esc(g?.targetDate ?? '')}"></label>`;
    modal(g ? 'Edit goal' : 'New goal', body, {
      onSubmit: async (fd) => {
        const payload = { name: fd.get('name'), targetAmount: Number(fd.get('targetAmount')), savedAmount: Number(fd.get('savedAmount') || 0), targetDate: fd.get('targetDate') || null };
        if (g) await api('/goals/' + g.id, { method: 'PUT', body: payload });
        else await api('/goals', { method: 'POST', body: payload });
        toast('Goal saved');
      },
    });
  }

  /* ---------------------------------------------------------- subscriptions */
  let subsCache = [];
  async function viewSubscriptions() {
    subsCache = await api('/subscriptions');
    ROUTES.subscriptions.after = null;
    const active = subsCache.filter((s) => s.active);
    const monthly = active.reduce((sum, s) => sum + Number(s.monthlyEquivalent), 0);
    return `
    <div class="page-head"><p class="muted">Every recurring charge, normalised to a monthly cost.</p>
      <button class="btn primary" data-action="add-sub">+ Add subscription</button></div>
    <div class="grid cols-3" style="margin-bottom:16px">
      <div class="card kpi"><div class="label">Monthly cost</div><div class="value">${inr(monthly)}</div><div class="sub">${active.length} active</div></div>
      <div class="card kpi"><div class="label">Yearly cost</div><div class="value">${inr(monthly * 12)}</div><div class="sub">at current plans</div></div>
    </div>
    <div class="card"><div class="list">${subsCache.map((s) => `
      <div class="item" style="${s.active ? '' : 'opacity:.55'}">
        <div class="dot" aria-hidden="true">${esc(s.name.charAt(0).toUpperCase())}</div>
        <div class="grow"><div class="title">${esc(s.name)} ${s.active ? '' : '<span class="badge">Paused</span>'}</div>
          <div class="meta">${esc(s.billingCycle.toLowerCase())} · next ${esc(fmtDate(s.nextBillingDate))}${s.daysUntilRenewal <= 7 ? ` · <span class="badge amber">in ${s.daysUntilRenewal} day${s.daysUntilRenewal === 1 ? '' : 's'}</span>` : ''}</div></div>
        <div class="amt">${inr2(s.amount)}<div class="meta">${inr(s.monthlyEquivalent)}/mo</div></div>
        <div class="actions">
          <button class="icon-btn" data-action="edit-sub" data-id="${s.id}" aria-label="Edit ${esc(s.name)}">✎</button>
          <button class="icon-btn" data-action="del-sub" data-id="${s.id}" data-name="${esc(s.name)}" aria-label="Delete ${esc(s.name)}">🗑</button></div>
      </div>`).join('') || '<div class="empty"><h3>No subscriptions tracked</h3><p>Add Netflix, Spotify, your gym or any recurring bill to see the true monthly cost.</p></div>'}
    </div></div>`;
  }

  function subForm(id) {
    const s = id ? subsCache.find((x) => String(x.id) === String(id)) : null;
    const body = `
      <label class="field">Name<input name="name" required maxlength="100" value="${esc(s?.name ?? '')}" placeholder="e.g. Netflix"></label>
      <div class="field-row">
        <label class="field">Amount (₹)<input name="amount" type="number" inputmode="decimal" min="0.01" step="0.01" required value="${esc(s?.amount ?? '')}"></label>
        <label class="field">Billing cycle<select name="billingCycle">${optionList(['WEEKLY', 'MONTHLY', 'QUARTERLY', 'YEARLY'].map((v) => ({ value: v, label: v.charAt(0) + v.slice(1).toLowerCase() })), s?.billingCycle || 'MONTHLY')}</select></label>
      </div>
      <label class="field">Next billing date<input name="nextBillingDate" type="date" required value="${esc(s?.nextBillingDate ?? todayStr())}"></label>
      <label class="field" style="display:flex;gap:8px;align-items:center"><input type="checkbox" name="active" style="width:auto;margin:0;min-height:0" ${s && !s.active ? '' : 'checked'}> Active</label>`;
    modal(s ? 'Edit subscription' : 'Add subscription', body, {
      onSubmit: async (fd) => {
        const payload = { name: fd.get('name'), amount: Number(fd.get('amount')), billingCycle: fd.get('billingCycle'), nextBillingDate: fd.get('nextBillingDate'), active: fd.get('active') === 'on' };
        if (s) await api('/subscriptions/' + s.id, { method: 'PUT', body: payload });
        else await api('/subscriptions', { method: 'POST', body: payload });
        toast('Subscription saved');
      },
    });
  }

  /* --------------------------------------------------------------- insights */
  async function viewInsights() {
    const list = await api('/insights');
    ROUTES.insights.after = null;
    return `<p class="muted" style="margin-bottom:14px">Personalised observations from your current month's activity, computed privately on the server from your own data.</p>
      <div class="stack" style="max-width:760px">${list.map(insightHtml).join('')}</div>`;
  }

  /* ----------------------------------------------------- global interactions */
  async function seedSample(btn) {
    btn.disabled = true;
    try { await api('/demo/seed', { method: 'POST' }); toast('Sample data loaded'); await render(); }
    catch (e) { toast(e.message); btn.disabled = false; }
  }

  document.addEventListener('click', async (e) => {
    const el = e.target.closest('[data-action]');
    if (!el) return;
    const { action, id } = el.dataset;
    try {
      switch (action) {
        case 'seed': await seedSample(el); break;
        case 'add-txn': txnForm(null); break;
        case 'import-stmt': statementImport(); break;
        case 'edit-txn': txnForm(txCache.find((t) => String(t.id) === id)); break;
        case 'del-txn': confirmDialog('Delete transaction?', 'This cannot be undone.', async () => { await api('/transactions/' + id, { method: 'DELETE' }); toast('Transaction deleted'); }); break;
        case 'add-budget': budgetForm(null, null); break;
        case 'edit-budget': budgetForm(el.dataset.cat, el.dataset.limit); break;
        case 'del-budget': confirmDialog('Remove budget?', 'Your transactions are not affected.', async () => { await api('/budgets/' + id, { method: 'DELETE' }); toast('Budget removed'); }, 'Remove'); break;
        case 'add-goal': await goalForm(null); break;
        case 'edit-goal': await goalForm(id); break;
        case 'del-goal': confirmDialog('Delete goal?', `"${el.dataset.name}" and its progress will be removed.`, async () => { await api('/goals/' + id, { method: 'DELETE' }); toast('Goal deleted'); }); break;
        case 'contribute':
          modal('Add money to goal', '<label class="field">Amount (₹)<input name="amount" type="number" inputmode="decimal" min="0.01" step="0.01" required></label>', {
            submitLabel: 'Add',
            onSubmit: async (fd) => { await api(`/goals/${id}/contribute`, { method: 'POST', body: { amount: Number(fd.get('amount')) } }); toast('Nice! Progress updated'); },
          });
          break;
        case 'add-sub': subForm(null); break;
        case 'edit-sub': subForm(id); break;
        case 'del-sub': confirmDialog('Delete subscription?', `"${el.dataset.name}" will no longer be tracked.`, async () => { await api('/subscriptions/' + id, { method: 'DELETE' }); toast('Subscription deleted'); }); break;
        default: break;
      }
    } catch (ex) { toast(ex.message); }
  });

  document.addEventListener('change', (e) => {
    if (e.target.id === 'f-type') { txFilter.type = e.target.value; render(); }
    if (e.target.id === 'f-cat') { txFilter.category = e.target.value; render(); }
  });

  function debounce(fn, ms) { let t; return (...a) => { clearTimeout(t); t = setTimeout(() => fn(...a), ms); }; }

  /* ------------------------------------------------------------------- auth */
  let authMode = 'login';
  function setAuthMode(mode) {
    authMode = mode;
    $$('.tab').forEach((t) => { const on = t.dataset.tab === mode; t.classList.toggle('active', on); t.setAttribute('aria-selected', String(on)); });
    $$('[data-only="register"]').forEach((el) => { el.hidden = mode !== 'register'; });
    $('#auth-form button[type=submit]').textContent = mode === 'login' ? 'Sign in' : 'Create account';
    $('#auth-form [name=password]').autocomplete = mode === 'login' ? 'current-password' : 'new-password';
    $('#auth-error').hidden = true;
  }

  function showAuth() {
    $('#app').hidden = true; $('#auth').hidden = false;
    document.title = 'RupeeWise - Smart personal finance for India';
  }

  function showApp() {
    $('#auth').hidden = true; $('#app').hidden = false;
    $('#who').textContent = state.user ? `${state.user.name} · ${state.user.email}` : '';
    if (!location.hash) location.hash = '#/dashboard';
    render();
  }

  function logout() {
    localStorage.removeItem('rw_token'); localStorage.removeItem('rw_user');
    state.token = null; state.user = null; state.cats = []; state.seq++;
    destroyCharts();
    if ($('#modal').open) $('#modal').close();
    showAuth();
  }

  $$('.tab').forEach((t) => t.addEventListener('click', () => setAuthMode(t.dataset.tab)));
  $('#auth-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const form = e.target; const err = $('#auth-error'); err.hidden = true;
    const fd = new FormData(form);
    const email = String(fd.get('email') || '').trim(); const password = String(fd.get('password') || '');
    const name = String(fd.get('name') || '').trim();
    if (authMode === 'register' && !name) { err.textContent = 'Please enter your name.'; err.hidden = false; return; }
    if (!/^\S+@\S+\.\S+$/.test(email)) { err.textContent = 'Please enter a valid email address.'; err.hidden = false; return; }
    if (password.length < 8) { err.textContent = 'Password must be at least 8 characters.'; err.hidden = false; return; }
    const btn = $('button[type=submit]', form); btn.disabled = true;
    try {
      const res = await api(authMode === 'login' ? '/auth/login' : '/auth/register', {
        method: 'POST', body: authMode === 'login' ? { email, password } : { name, email, password },
      });
      state.token = res.token; state.user = res.user;
      localStorage.setItem('rw_token', res.token); localStorage.setItem('rw_user', JSON.stringify(res.user));
      form.reset();
      location.hash = '#/dashboard';
      showApp();
    } catch (ex) { err.textContent = ex.message; err.hidden = false; }
    finally { btn.disabled = false; }
  });

  $('#logout').addEventListener('click', logout);
  $('#logout-m').addEventListener('click', logout);
  $('#month').addEventListener('change', (e) => { if (e.target.value) { state.month = e.target.value; render(); } });
  window.addEventListener('hashchange', render);

  /* ------------------------------------------------------------------- boot */
  buildNav();
  setAuthMode('login');
  if (state.token) showApp(); else showAuth();
})();
