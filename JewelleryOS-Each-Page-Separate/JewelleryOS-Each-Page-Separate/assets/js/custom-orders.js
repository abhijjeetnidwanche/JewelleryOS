/* Standalone JavaScript for custom-orders.html connected to JewelleryOS Spring Boot PostgreSQL API. */
const apiFetch = (path, options = {}, timeoutMs = 15000) => window.JewelleryAuth.apiFetch(path, options, timeoutMs);

const API = {
  me: '/api/auth/me',
  customers: '/api/customers',
  orders: '/api/orders',
  orderById: id => '/api/orders/' + encodeURIComponent(id),
  orderStatus: id => '/api/orders/' + encodeURIComponent(id) + '/status'
};

const pg = 'ord';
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

function makeIdempotencyKey() {
  if (window.crypto && typeof crypto.randomUUID === 'function') {
    return 'ord-' + crypto.randomUUID();
  }
  return 'ord-' + Date.now() + '-' + Math.random().toString(36).slice(2, 10);
}

const ORDER_STATUSES = ['Quoted', 'Advance taken', 'In production', 'Ready', 'Delivered'];

const state = {
  shopName: 'My Jewellers',
  customers: [],
  orders: [],
  loading: true,
  saving: false,
  updatingId: null,
  error: '',
  draft: {
    cust: '',
    customerId: null,
    design: '',
    price: '',
    adv: '',
    due: ''
  },
  draftKey: makeIdempotencyKey(),
  editModal: null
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

function formatCustomerOption(c) {
  if (c.walkIn) return c.name;
  return c.mobile ? `${c.name} — ${c.mobile}` : c.name;
}

function resolveCustomerSelection(rawVal) {
  const trimmed = String(rawVal || '').trim().toLowerCase();
  if (!trimmed) return null;
  const match = state.customers.find(c =>
    formatCustomerOption(c).toLowerCase() === trimmed ||
    c.name.toLowerCase() === trimmed ||
    (!c.walkIn && c.mobile && c.mobile.toLowerCase() === trimmed)
  );
  return match || null;
}

function onDraftChange(field, value) {
  state.draft[field] = value;
  if (field === 'cust') {
    const matched = resolveCustomerSelection(value);
    state.draft.customerId = matched ? matched.id : null;
  }
  state.draftKey = makeIdempotencyKey();
}

function onEditChange(field, value) {
  if (!state.editModal) return;
  state.editModal[field] = value;
  if (field === 'cust') {
    const matched = resolveCustomerSelection(value);
    state.editModal.customerId = matched ? matched.id : null;
  }
  if (field === 'price' || field === 'adv') {
    const balEl = $('#ed_bal');
    if (balEl) {
      const qPaise = P(state.editModal.price || '0', 2);
      const aPaise = P(state.editModal.adv || '0', 2);
      balEl.textContent = M(qPaise - aPaise);
    }
  }
}

async function loadAllData() {
  state.error = '';
  const [custs, orders] = await Promise.all([
    apiFetch(API.customers + '?includeWalkIn=false'),
    apiFetch(API.orders)
  ]);
  state.customers = Array.isArray(custs) ? custs : [];
  state.orders = Array.isArray(orders) ? orders : [];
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
    state.error = err.message || 'Failed to load custom orders from PostgreSQL.';
    toast(state.error, true);
  } finally {
    state.loading = false;
    R();
  }
}

function validateOrderInput(fields, requireAdvance = false) {
  const custRaw = String(fields.cust || '').trim();
  if (!custRaw) {
    return { error: 'Customer is required' };
  }
  if (custRaw.length > 150) {
    return { error: 'Customer name must be at most 150 characters' };
  }

  const design = String(fields.design || '').trim();
  if (!design) {
    return { error: 'Design and metal is required' };
  }
  if (design.length > 300) {
    return { error: 'Design and metal must be at most 300 characters' };
  }

  const priceRaw = String(fields.price ?? '').trim();
  if (!priceRaw || !/^\d+(\.\d{1,2})?$/.test(priceRaw)) {
    return { error: 'Enter a valid quoted price' };
  }
  const pricePaise = P(priceRaw, 2);
  if (pricePaise < 0n) {
    return { error: 'Quoted price cannot be negative' };
  }

  const advRaw = String(fields.adv ?? '').trim();
  let advPaise = 0n;
  if (advRaw) {
    if (!/^\d+(\.\d{1,2})?$/.test(advRaw)) {
      return { error: 'Enter a valid advance amount' };
    }
    advPaise = P(advRaw, 2);
    if (advPaise < 0n) {
      return { error: 'Advance received cannot be negative' };
    }
  } else if (requireAdvance) {
    advPaise = 0n;
  }

  if (advPaise > pricePaise) {
    return { error: 'Advance received cannot exceed quoted price' };
  }

  const dueRaw = String(fields.due || '').trim();
  if (dueRaw && !/^\d{4}-\d{2}-\d{2}$/.test(dueRaw)) {
    return { error: 'Enter a valid promised date' };
  }

  const matched = resolveCustomerSelection(custRaw);
  return {
    customerId: matched ? matched.id : null,
    customerName: matched ? matched.name : custRaw,
    designAndMetal: design,
    quotedPrice: Number((Number(pricePaise) / 100).toFixed(2)),
    advanceReceived: Number((Number(advPaise) / 100).toFixed(2)),
    promisedDate: dueRaw || null
  };
}

async function addRec() {
  if (state.saving) return;

  state.draft.cust = $('#f_cust') ? $('#f_cust').value : state.draft.cust;
  state.draft.design = $('#f_design') ? $('#f_design').value : state.draft.design;
  state.draft.price = $('#f_price') ? $('#f_price').value : state.draft.price;
  state.draft.adv = $('#f_adv') ? $('#f_adv').value : state.draft.adv;
  state.draft.due = $('#f_due') ? $('#f_due').value : state.draft.due;

  const check = validateOrderInput(state.draft);
  if (check.error) {
    toast(check.error, true);
    return;
  }

  state.saving = true;
  R();

  try {
    const saved = await apiFetch(API.orders, {
      method: 'POST',
      headers: { 'Idempotency-Key': state.draftKey },
      body: JSON.stringify({
        ...check,
        idempotencyKey: state.draftKey
      })
    });
    await loadAllData();
    state.draft = { cust: '', customerId: null, design: '', price: '', adv: '', due: '' };
    state.draftKey = makeIdempotencyKey();
    toast('Custom orders: added ' + (saved?.orderNumber ? saved.orderNumber + ' – ' : '') + (saved?.customerName || check.customerName));
  } catch (err) {
    toast(err.message || 'Failed to save custom order to PostgreSQL.', true);
  } finally {
    state.saving = false;
    R();
  }
}

function openEditModal(orderId) {
  const o = state.orders.find(x => x.id === orderId);
  if (!o) return;
  state.editModal = {
    id: o.id,
    orderNumber: o.orderNumber,
    cust: o.customerName || '',
    customerId: o.customerId || null,
    design: o.designAndMetal || '',
    price: String(o.quotedPrice ?? '0'),
    adv: String(o.advanceReceived ?? '0'),
    due: o.promisedDate || '',
    status: o.status || ORDER_STATUSES[0]
  };
  R();
}

function closeEditModal() {
  if (state.saving) return;
  state.editModal = null;
  R();
}

async function saveEditOrder() {
  if (!state.editModal || state.saving) return;

  state.editModal.cust = $('#ed_cust') ? $('#ed_cust').value : state.editModal.cust;
  state.editModal.design = $('#ed_design') ? $('#ed_design').value : state.editModal.design;
  state.editModal.price = $('#ed_price') ? $('#ed_price').value : state.editModal.price;
  state.editModal.adv = $('#ed_adv') ? $('#ed_adv').value : state.editModal.adv;
  state.editModal.due = $('#ed_due') ? $('#ed_due').value : state.editModal.due;
  state.editModal.status = $('#ed_status') ? $('#ed_status').value : state.editModal.status;

  const check = validateOrderInput(state.editModal, true);
  if (check.error) {
    toast(check.error, true);
    return;
  }

  state.saving = true;
  R();

  try {
    const updated = await apiFetch(API.orderById(state.editModal.id), {
      method: 'PUT',
      body: JSON.stringify({
        ...check,
        status: state.editModal.status
      })
    });
    await loadAllData();
    state.editModal = null;
    toast('Custom order ' + (updated?.orderNumber || '') + ' updated');
  } catch (err) {
    toast(err.message || 'Failed to update custom order.', true);
  } finally {
    state.saving = false;
    R();
  }
}

async function updateOrderStatus(orderId, nextStatus) {
  if (state.updatingId !== null) return;
  state.updatingId = orderId;
  try {
    const updated = await apiFetch(API.orderStatus(orderId), {
      method: 'PATCH',
      body: JSON.stringify({ status: nextStatus })
    });
    const idx = state.orders.findIndex(o => o.id === orderId);
    if (idx !== -1 && updated) {
      state.orders[idx] = updated;
    }
    toast(`Custom orders: ${updated?.customerName || 'Order'} is now ${nextStatus}`);
  } catch (err) {
    toast(err.message || 'Failed to update order status.', true);
  } finally {
    state.updatingId = null;
    R();
  }
}

function statusClass(status) {
  if (status === ORDER_STATUSES[ORDER_STATUSES.length - 1]) return 'c-ok';
  if (ORDER_STATUSES.indexOf(status) > 0) return 'c-warn';
  return '';
}

function editOrderForm() {
  const m = state.editModal;
  if (!m) return '';
  const balPaise = P(m.price || '0', 2) - P(m.adv || '0', 2);
  return `<div class=ov><div class=card><h3>Edit custom order ${E(m.orderNumber || '')}</h3>` +
    `<div class=f>` +
    `<div><label for="ed_cust">Customer</label><input id="ed_cust" list="ord_cust_dl" value="${E(m.cust)}" oninput="onEditChange('cust',this.value)"></div>` +
    `<div><label for="ed_design">Design and metal</label><input id="ed_design" value="${E(m.design)}" oninput="onEditChange('design',this.value)"></div>` +
    `<div><label for="ed_price">Quoted price (₹)</label><input id="ed_price" inputmode="decimal" value="${E(m.price)}" oninput="onEditChange('price',this.value)"></div>` +
    `<div><label for="ed_adv">Advance received (₹)</label><input id="ed_adv" inputmode="decimal" value="${E(m.adv)}" oninput="onEditChange('adv',this.value)"></div>` +
    `<div><label for="ed_due">Promised date</label><input id="ed_due" type=date value="${E(m.due)}" oninput="onEditChange('due',this.value)"></div>` +
    `<div><label for="ed_status">Status</label><select id="ed_status" onchange="onEditChange('status',this.value)">${ORDER_STATUSES.map(x => `<option ${x === m.status ? 'selected' : ''}>${E(x)}</option>`).join('')}</select></div>` +
    `</div>` +
    `<div class=lg><span>Remaining balance</span><b id="ed_bal">${M(balPaise)}</b></div>` +
    `<button class=b type="button" ${state.saving ? 'disabled' : ''} onclick="saveEditOrder()">${state.saving ? 'Saving…' : 'Save order'}</button> ` +
    `<button class=g type="button" ${state.saving ? 'disabled' : ''} onclick="closeEditModal()">Cancel</button>` +
    `</div></div>`;
}

function modList() {
  const custList = `<datalist id="ord_cust_dl">${state.customers.map(c => `<option value="${E(formatCustomerOption(c))}">`).join('')}</datalist>`;

  const formCard = `<div class=card><h3>New entry</h3><div class=f>` +
    `<div><label for="f_cust">Customer</label><input id="f_cust" list="ord_cust_dl" inputmode=text value="${E(state.draft.cust)}" oninput="onDraftChange('cust',this.value)" onkeydown="if(event.key==='Enter')addRec()">${custList}</div>` +
    `<div><label for="f_design">Design and metal</label><input id="f_design" inputmode=text value="${E(state.draft.design)}" oninput="onDraftChange('design',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_price">Quoted price (₹)</label><input id="f_price" inputmode=text value="${E(state.draft.price)}" oninput="onDraftChange('price',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_adv">Advance received (₹)</label><input id="f_adv" inputmode=text value="${E(state.draft.adv)}" oninput="onDraftChange('adv',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_due">Promised date</label><input id="f_due" type=date value="${E(state.draft.due)}" oninput="onDraftChange('due',this.value)"></div>` +
    `<div><label>&nbsp;</label><button class=b type="button" ${state.saving ? 'disabled' : ''} onclick="addRec()">${state.saving ? 'Adding…' : 'Add'}</button></div>` +
    `</div></div>`;

  let listContent;
  if (state.loading) {
    listContent = '<p class="mu">Loading custom orders…</p>';
  } else if (state.error && !state.orders.length) {
    listContent = `<p class="bad">${E(state.error)}</p>`;
  } else if (state.orders.length) {
    listContent = `<table><tr><th>Customer</th><th>Design and metal</th><th class=n>Quoted price</th><th class=n>Advance received</th><th class=n>Balance</th><th>Promised date</th><th>Status</th><th></th></tr>` +
      state.orders.map(o =>
        `<tr><td>${E(o.customerName)}</td><td>${E(o.designAndMetal)}</td><td class=n>${Mdec(o.quotedPrice)}</td><td class=n>${Mdec(o.advanceReceived)}</td><td class=n>${Mdec(o.balanceAmount)}</td><td>${E(o.promisedDate || '')}</td><td><select class="stt ${statusClass(o.status)}" ${state.updatingId === o.id ? 'disabled' : ''} onchange="updateOrderStatus(${o.id}, this.value)">${ORDER_STATUSES.map(x => `<option ${x === o.status ? 'selected' : ''}>${E(x)}</option>`).join('')}</select></td><td><button class=g type="button" onclick="openEditModal(${o.id})">Edit</button></td></tr>`
      ).join('') +
      '</table>';
  } else {
    listContent = emp('Nothing here yet', 'Add the first entry using the form above.');
  }

  return `<h2>Custom orders</h2>${formCard}<div class=card>${listContent}</div>`;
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
  $('#app').innerHTML = modList();
  $('#o').innerHTML = state.editModal ? editOrderForm() : '';
}

addEventListener('keydown', e => {
  if (e.key === 'n' && !e.metaKey && !e.ctrlKey && !/INPUT|SELECT|TEXTAREA/.test(document.activeElement.tagName)) {
    location.href = 'new-sale.html';
  }
});

R();
loadInitialData();
