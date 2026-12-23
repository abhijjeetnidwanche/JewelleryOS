/* Standalone JavaScript for purchases.html connected to JewelleryOS Spring Boot PostgreSQL API. */
const API_BASE = window.JewelleryAuth ? window.JewelleryAuth.API_BASE : '';

const API = {
  me: '/api/auth/me',
  suppliers: '/api/suppliers',
  products: '/api/products',
  purchases: '/api/purchases'
};

const AUTH_KEY = 'jewelleryos.jwt.v1';
const pg = 'buy';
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

const Mdec = v => {
  const p = P(v, 2);
  const n = p < 0n, a = n ? -p : p, f = a % 100n;
  return (n ? '-' : '') + '₹' + Number(a / 100n).toLocaleString('en-IN') + (f ? '.' + String(f).padStart(2, '0') : '');
};

function makeIdempotencyKey() {
  if (window.crypto && typeof crypto.randomUUID === 'function') {
    return 'pur-' + crypto.randomUUID();
  }
  return 'pur-' + Date.now() + '-' + Math.random().toString(36).slice(2, 10);
}

const state = {
  token: sessionStorage.getItem(AUTH_KEY) || '',
  shopName: 'My Jewellers',
  suppliers: [],
  products: [],
  purchases: [],
  loading: true,
  saving: false,
  error: '',
  draft: {
    supplierId: '',
    productId: '',
    quantity: '1',
    costEach: '',
    paidNow: '0',
    billNo: ''
  },
  draftKey: makeIdempotencyKey()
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

const apiFetch = (path, options = {}, timeoutMs = 15000) => window.JewelleryAuth.apiFetch(path, options, timeoutMs);

function formatDate(isoOrDate) {
  if (!isoOrDate) return '';
  return String(isoOrDate).slice(0, 10);
}

function onDraftChange(field, value) {
  state.draft[field] = value;
  state.draftKey = makeIdempotencyKey();
}

function syncDraftSelectionDefaults() {
  if (state.suppliers.length) {
    const hasSup = state.suppliers.some(s => String(s.id) === String(state.draft.supplierId));
    if (!hasSup) state.draft.supplierId = String(state.suppliers[0].id);
  } else {
    state.draft.supplierId = '';
  }

  if (state.products.length) {
    const hasProd = state.products.some(p => String(p.id) === String(state.draft.productId));
    if (!hasProd) state.draft.productId = String(state.products[0].id);
  } else {
    state.draft.productId = '';
  }
}

async function loadAllData() {
  state.error = '';
  const [sups, prods, buys] = await Promise.all([
    apiFetch(API.suppliers),
    apiFetch(API.products),
    apiFetch(API.purchases)
  ]);
  state.suppliers = Array.isArray(sups) ? sups : [];
  state.products = Array.isArray(prods) ? prods : [];
  state.purchases = Array.isArray(buys) ? buys : [];
  syncDraftSelectionDefaults();
}

async function loadInitialData() {
  state.loading = true;
  state.error = '';
  R();
  try {
    const [meResult, dataResult] = await Promise.allSettled([
      apiFetch(API.me),
      loadAllData()
    ]);
    if (meResult.status === 'fulfilled' && meResult.value?.organization?.name) {
      state.shopName = meResult.value.organization.name;
    }
    if (dataResult.status === 'rejected') {
      throw dataResult.reason;
    }
  } catch (err) {
    state.error = err.message || 'Failed to load purchases from PostgreSQL.';
    toast(state.error, true);
  } finally {
    state.loading = false;
    R();
  }
}

function validatePurchaseInput(draft) {
  const supplierId = parseInt(draft.supplierId, 10);
  if (!supplierId || !state.suppliers.some(s => s.id === supplierId)) {
    return { error: 'Add a supplier first' };
  }

  const productId = parseInt(draft.productId, 10);
  if (!productId || !state.products.some(p => p.id === productId)) {
    return { error: 'Select an item' };
  }

  const qtyRaw = String(draft.quantity ?? '').trim();
  if (!/^\d+$/.test(qtyRaw) || parseInt(qtyRaw, 10) < 1) {
    return { error: 'Enter a valid quantity of at least 1' };
  }
  const quantity = parseInt(qtyRaw, 10);

  const costRaw = String(draft.costEach ?? '').trim();
  if (!costRaw || !/^\d+(\.\d{1,2})?$/.test(costRaw)) {
    return { error: 'Enter an item, quantity and cost' };
  }
  const costPaise = P(costRaw, 2);
  if (costPaise <= 0n) {
    return { error: 'Enter an item, quantity and cost' };
  }

  const paidRaw = String(draft.paidNow ?? '').trim() || '0';
  if (!/^\d+(\.\d{1,2})?$/.test(paidRaw)) {
    return { error: 'Enter a valid paid amount' };
  }
  const paidPaise = P(paidRaw, 2);
  if (paidPaise < 0n) {
    return { error: 'Paid amount cannot be negative' };
  }

  const totalPaise = costPaise * B(quantity);
  if (paidPaise > totalPaise) {
    return { error: 'Paid amount cannot exceed total purchase amount' };
  }

  const billNo = String(draft.billNo ?? '').trim();
  if (billNo.length > 80) {
    return { error: 'Supplier bill number must be at most 80 characters' };
  }

  return {
    supplierId,
    productId,
    quantity,
    costPerItem: Number((Number(costPaise) / 100).toFixed(2)),
    paidAmount: Number((Number(paidPaise) / 100).toFixed(2)),
    supplierBillNumber: billNo || null
  };
}

async function saveBuy() {
  if (state.saving) return;

  state.draft.supplierId = $('#bs') ? $('#bs').value : state.draft.supplierId;
  state.draft.productId = $('#bk') ? $('#bk').value : state.draft.productId;
  state.draft.quantity = $('#bq') ? $('#bq').value : state.draft.quantity;
  state.draft.costEach = $('#bc') ? $('#bc').value : state.draft.costEach;
  state.draft.paidNow = $('#bp') ? $('#bp').value : state.draft.paidNow;
  state.draft.billNo = $('#bn') ? $('#bn').value : state.draft.billNo;

  const check = validatePurchaseInput(state.draft);
  if (check.error) {
    toast(check.error, true);
    return;
  }

  state.saving = true;
  R();

  try {
    const saved = await apiFetch(API.purchases, {
      method: 'POST',
      headers: { 'Idempotency-Key': state.draftKey },
      body: JSON.stringify({
        ...check,
        idempotencyKey: state.draftKey
      })
    });
    await loadAllData();
    state.draft.quantity = '1';
    state.draft.costEach = '';
    state.draft.paidNow = '0';
    state.draft.billNo = '';
    state.draftKey = makeIdempotencyKey();
    toast((saved?.quantity || check.quantity) + ' × ' + (saved?.productSku || 'item') + ' received from ' + (saved?.supplierName || 'supplier'));
  } catch (err) {
    toast(err.message || 'Failed to save purchase to database.', true);
  } finally {
    state.saving = false;
    R();
  }
}

const inp = (id, l, v, t) => `<div><label for="${id}">${l}</label><input id="${id}" value="${E(v)}" ${t || ''}></div>`;

function buy() {
  const supplierOpts = state.suppliers.length
    ? state.suppliers.map(s => `<option value="${s.id}" ${String(s.id) === String(state.draft.supplierId) ? 'selected' : ''}>${E(s.name)}</option>`).join('')
    : '<option value="">Add a supplier first</option>';

  const productOpts = state.products.length
    ? state.products.map(p => `<option value="${p.id}" ${String(p.id) === String(state.draft.productId) ? 'selected' : ''}>${E(p.sku)} ${E(p.name)}</option>`).join('')
    : '<option value="">No items available</option>';

  const formCard = `<div class=card><h3>Receive stock from a supplier</h3><div class=f><div><label for=bs>Supplier</label><select id=bs onchange="onDraftChange('supplierId',this.value)">${supplierOpts}</select></div><div><label for=bk>Item</label><select id=bk onchange="onDraftChange('productId',this.value)">${productOpts}</select></div>${inp('bq', 'Quantity', state.draft.quantity, 'inputmode="numeric" oninput="onDraftChange(\'quantity\',this.value)"')}${inp('bc', 'Cost each (₹)', state.draft.costEach, 'inputmode="decimal" oninput="onDraftChange(\'costEach\',this.value)"')}${inp('bp', 'Paid now (₹)', state.draft.paidNow, 'inputmode="decimal" oninput="onDraftChange(\'paidNow\',this.value)"')}${inp('bn', 'Supplier bill no.', state.draft.billNo, 'oninput="onDraftChange(\'billNo\',this.value)" onkeydown="if(event.key===\'Enter\')saveBuy()"')}<div><label>&nbsp;</label><button class=b type="button" ${state.saving ? 'disabled' : ''} onclick="saveBuy()">${state.saving ? 'Receiving…' : 'Receive stock'}</button></div></div></div>`;

  let historyContent;
  if (state.loading) {
    historyContent = '<p class="mu">Loading purchases…</p>';
  } else if (state.error && !state.purchases.length && !state.suppliers.length) {
    historyContent = `<p class="bad">${E(state.error)}</p>`;
  } else if (state.purchases.length) {
    historyContent = `<table><tr><th>Date</th><th>Supplier</th><th>Bill</th><th>Item</th><th class=n>Qty</th><th class=n>Total</th><th class=n>Unpaid</th></tr>` +
      state.purchases.map(b =>
        `<tr><td>${E(formatDate(b.purchaseDate))}</td><td>${E(b.supplierName)}</td><td>${E(b.supplierBillNumber || '')}</td><td>${E(b.productSku)}</td><td class=n>${b.quantity}</td><td class=n>${Mdec(b.totalAmount)}</td><td class=n>${Mdec(b.balanceAmount)}</td></tr>`
      ).join('') +
      '</table>';
  } else {
    historyContent = emp('No purchases yet', 'Receiving stock raises the quantity on hand and updates your cost.');
  }

  return `<h2>Purchases</h2>${formCard}<div class=card>${historyContent}</div>`;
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
const emp = (h, p) => `<div class=emp>${ico('prods', 44)}<h3>${E(h)}</h3><p>${E(p)}</p></div>`;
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
  $('#app').innerHTML = buy();
  $('#o').innerHTML = '';
}

addEventListener('keydown', e => {
  if (e.key === 'n' && !e.metaKey && !e.ctrlKey && !/INPUT|SELECT|TEXTAREA/.test(document.activeElement.tagName)) {
    location.href = 'new-sale.html';
  }
});

R();
loadInitialData();
