/* Standalone JavaScript for reports.html connected to JewelleryOS Spring Boot PostgreSQL API. */
const apiFetch = (path, options = {}, timeoutMs = 15000) => window.JewelleryAuth.apiFetch(path, options, timeoutMs);

const API = {
  me: '/api/auth/me',
  reports: '/api/reports'
};

const pg = 'rpt';
const B = BigInt;
const $ = s => document.querySelector(s);
const E = s => String(s ?? '').replace(/[&<>"']/g, c => '&#' + c.charCodeAt(0) + ';');

const P = (s, d) => {
  s = String(s ?? '').replace(/[^0-9.\-]/g, '') || '0';
  const n = s[0] === '-';
  if (n) s = s.slice(1);
  let [a, b = ''] = s.split('.');
  b = (b + '0'.repeat(d)).slice(0, d);
  const v = B(a || 0) * 10n ** B(d) + B(b || 0);
  return n ? -v : v;
};

const M = p => {
  const n = p < 0n, a = n ? -p : p, f = a % 100n;
  return (n ? '-' : '') + '₹' + Number(a / 100n).toLocaleString('en-IN') + (f ? '.' + String(f).padStart(2, '0') : '');
};

const Mdec = v => M(P(v, 2));

const formatWeightDecimal = mg => {
  const n = mg < 0n;
  const a = n ? -mg : mg;
  return (n ? '-' : '') + (a / 1000n) + '.' + String(a % 1000n).padStart(3, '0');
};

const Gdec = v => formatWeightDecimal(P(v, 3)) + ' g';

const state = {
  shopName: 'My Jewellers',
  loading: true,
  error: '',
  report: null
};

function toast(m, isError = false) {
  const t = $('#t');
  t.innerHTML = (isError ? '<span style="color:var(--bad);font-weight:700">!</span> ' : ico('ck')) + E(m);
  t.style.display = 'flex';
  t.classList.remove('in');
  void t.offsetWidth;
  t.classList.add('in');
  clearTimeout(toast.h);
  toast.h = setTimeout(() => { t.style.display = 'none'; }, 3500);
}

async function loadInitialData() {
  state.loading = true;
  state.error = '';
  R();
  try {
    const [meResult, reportResult] = await Promise.allSettled([
      apiFetch(API.me),
      apiFetch(API.reports)
    ]);
    if (meResult.status === 'fulfilled' && meResult.value?.organization?.name) {
      state.shopName = meResult.value.organization.name;
    }
    if (reportResult.status === 'rejected') {
      throw reportResult.reason;
    }
    state.report = reportResult.value || null;
  } catch (err) {
    state.error = err.message || 'Failed to load reports from PostgreSQL.';
    toast(state.error, true);
  } finally {
    state.loading = false;
    R();
  }
}

function rpt() {
  if (state.loading) {
    return '<h2>Reports</h2><div class=card><p class="mu">Loading reports…</p></div>';
  }
  if (state.error && !state.report) {
    return `<h2>Reports</h2><div class=card><p class="bad">${E(state.error)}</p></div>`;
  }

  const data = state.report || {};
  const dayClose = Array.isArray(data.dayClose) ? data.dayClose : [];
  const salesLast7Days = Array.isArray(data.salesLast7Days) ? data.salesLast7Days : [];
  const stockByPurity = Array.isArray(data.stockByPurity) ? data.stockByPurity : [];
  const topCustomers = Array.isArray(data.topCustomers) ? data.topCustomers : [];
  const supplierBalances = Array.isArray(data.supplierBalances) ? data.supplierBalances : [];

  const tb = (h, r) => `<table><tr>${h.map((x, i) => `<th class="${i ? 'n' : ''}">${x}</th>`).join('')}</tr>${r.map(w => `<tr>${w.map((x, i) => `<td class="${i ? 'n' : ''}">${x}</td>`).join('')}</tr>`).join('')}</table>`;

  const dayCloseHtml = dayClose.length
    ? tb(['Method', 'Received'], dayClose.map(m => [E(m.methodLabel || m.methodCode), Mdec(m.receivedAmount)]))
    : tb(['Method', 'Received'], [['Cash', '₹0'], ['UPI', '₹0'], ['Card', '₹0'], ['Bank transfer', '₹0'], ['Other', '₹0']]);

  const salesHtml = salesLast7Days.length
    ? tb(['Date', 'Invoices', 'Total'], salesLast7Days.map(d => [E(d.date), d.invoiceCount ?? 0, Mdec(d.totalAmount)]))
    : '<p class="mu">No sales records yet.</p>';

  const stockHtml = stockByPurity.length
    ? tb(
        ['Purity', 'Pieces', 'Net weight', 'Fine weight', 'Value at cost'],
        stockByPurity.map(s => [E(s.label || s.purityCode), s.pieces ?? 0, Gdec(s.netWeight), Gdec(s.fineWeight), Mdec(s.valueAtCost)])
      )
    : '<p class="mu">No available stock in inventory.</p>';

  const customersHtml = topCustomers.length
    ? tb(
        ['Customer', 'Bought', 'Owes you'],
        topCustomers.map(c => [E(c.customerName), Mdec(c.totalBought), Mdec(c.balanceDue)])
      )
    : '<p class="mu">No customer records yet.</p>';

  const suppliersHtml = supplierBalances.length
    ? tb(
        ['Supplier', 'You owe'],
        supplierBalances.map(s => [E(s.supplierName), Mdec(s.balanceDue)])
      )
    : '<p class="mu">No suppliers yet.</p>';

  return `<h2>Reports</h2>` +
    `<div class=card><h3>Day close: money received today</h3>${dayCloseHtml}</div>` +
    `<div class=card><h3>Sales, last 7 days</h3>${salesHtml}</div>` +
    `<div class=card><h3>Stock by metal and purity</h3>${stockHtml}</div>` +
    `<div class=card><h3>Top customers</h3>${customersHtml}</div>` +
    `<div class=card><h3>Suppliers you are owed by or owe</h3>${suppliersHtml}</div>`;
}

const IC = {
  home: '<path d="M3 11l9-8 9 8"/><path d="M5 10v10h14V10"/>',
  sales: '<path d="M6 3h12v18l-3-2-3 2-3-2-3 2z"/><path d="M9 8h6M9 12h6"/>',
  custs: '<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 4-6 8-6s8 2 8 6"/>',
  prods: '<path d="M6 3h12l4 6-10 12L2 9z"/><path d="M2 9h20M9 3l3 6 3-6M12 21L9 9M12 21l3-12"/>',
  buy: '<path d="M3 8l9-5 9 5v8l-9 5-9-5z"/><path d="M3 8l9 5 9-5M12 13v8"/>',
  sup: '<path d="M4 21V5l8-2v18M12 9h8v12M7 9h2M7 13h2M7 17h2"/>',
  rep: '<path d="M14 6a4 4 0 0 0 5 5l-9 9a2.8 2.8 0 0 1-4-4z"/>',
  ord: '<path d="M4 20l1-5L17 3l4 4L9 19z"/>',
  kar: '<path d="M4 20h16M7 20v-4h10v4M6 12h12l2-4H4z"/>',
  sch: '<circle cx="12" cy="12" r="9"/><path d="M12 7v10M9 10h5a2 2 0 0 1 0 4H9"/>',
  rpt: '<path d="M4 20V10M10 20V4M16 20v-8M22 20H2"/>',
  sets: '<path d="M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12"/><circle cx="16" cy="6" r="2"/><circle cx="10" cy="12" r="2"/><circle cx="18" cy="18" r="2"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  ck: '<path d="M5 13l4 4L19 7"/>'
};
const ico = (k, z = 18) => `<svg viewBox="0 0 24 24" width="${z}" height="${z}" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${IC[k]}</svg>`;
const NAV = [['home', 'Home'], ['sales', 'Sales'], ['custs', 'Customers'], ['-', 'Stock'], ['prods', 'Products'], ['buy', 'Purchases'], ['sup', 'Suppliers'], ['-', 'Work in progress'], ['rep', 'Repairs'], ['ord', 'Custom orders'], ['kar', 'Karigar jobs'], ['sch', 'Gold schemes'], ['-', 'Business'], ['rpt', 'Reports'], ['sets', 'Settings']];
const NAV_LINKS = {
  home: 'dashboard.html', sales: 'sales.html', custs: 'customers.html', prods: 'products.html',
  buy: 'purchases.html', sup: 'suppliers.html', rep: 'repairs.html', ord: 'custom-orders.html',
  kar: 'karigar-jobs.html', sch: 'gold-schemes.html', rpt: 'reports.html', sets: 'settings.html'
};

function R() {
  $('#sb').innerHTML = `<h1>${ico('prods', 22)}<span>${E(state.shopName)}</span></h1><button class=new onclick="location.href='new-sale.html'">${ico('plus')}New sale</button>` +
    NAV.map(([k, l]) => k === '-' ? `<div class=gh>${l}</div>` : `<button class="${pg === k ? 'on' : ''}" onclick="location.href='${NAV_LINKS[k] || 'dashboard.html'}'">${ico(k)}${l}</button>`).join('') +
    '<div class=hint>Press N for a new sale</div>';
  $('#app').innerHTML = rpt();
  $('#o').innerHTML = '';
}

addEventListener('keydown', e => {
  if (e.key === 'n' && !e.metaKey && !e.ctrlKey && !/INPUT|SELECT|TEXTAREA/.test(document.activeElement.tagName)) {
    location.href = 'new-sale.html';
  }
});

R();
loadInitialData();
