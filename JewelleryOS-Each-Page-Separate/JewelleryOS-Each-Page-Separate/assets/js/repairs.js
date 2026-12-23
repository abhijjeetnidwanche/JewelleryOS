/* Standalone JavaScript for repairs.html connected to JewelleryOS Spring Boot PostgreSQL API. */
const apiFetch = (path, options = {}, timeoutMs = 15000) => window.JewelleryAuth.apiFetch(path, options, timeoutMs);

const API = {
  me: '/api/auth/me',
  customers: '/api/customers',
  repairs: '/api/repairs',
  repairStatus: id => '/api/repairs/' + encodeURIComponent(id) + '/status'
};

const pg = 'rep';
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
    return 'rep-' + crypto.randomUUID();
  }
  return 'rep-' + Date.now() + '-' + Math.random().toString(36).slice(2, 10);
}

const REPAIR_STATUSES = ['Received', 'Estimated', 'In repair', 'Ready', 'Delivered'];

const state = {
  shopName: 'My Jewellers',
  customers: [],
  repairs: [],
  loading: true,
  saving: false,
  updatingId: null,
  error: '',
  draft: {
    cust: '',
    customerId: null,
    item: '',
    issue: '',
    est: '',
    due: ''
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

async function loadAllData() {
  state.error = '';
  const [custs, repairs] = await Promise.all([
    apiFetch(API.customers + '?includeWalkIn=false'),
    apiFetch(API.repairs)
  ]);
  state.customers = Array.isArray(custs) ? custs : [];
  state.repairs = Array.isArray(repairs) ? repairs : [];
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
    state.error = err.message || 'Failed to load repairs from PostgreSQL.';
    toast(state.error, true);
  } finally {
    state.loading = false;
    R();
  }
}

function validateRepairInput(draft) {
  const custRaw = String(draft.cust || '').trim();
  if (!custRaw) {
    return { error: 'Customer is required' };
  }
  if (custRaw.length > 150) {
    return { error: 'Customer name must be at most 150 characters' };
  }

  const item = String(draft.item || '').trim();
  if (!item) {
    return { error: 'Item is required' };
  }
  if (item.length > 180) {
    return { error: 'Item name must be at most 180 characters' };
  }

  const issue = String(draft.issue || '').trim();
  if (issue.length > 2000) {
    return { error: 'Issue and instructions must be at most 2000 characters' };
  }

  const estRaw = String(draft.est ?? '').trim();
  let estimatedAmount = 0;
  if (estRaw) {
    if (!/^\d+(\.\d{1,2})?$/.test(estRaw)) {
      return { error: 'Enter a valid estimate amount' };
    }
    const estPaise = P(estRaw, 2);
    if (estPaise < 0n) {
      return { error: 'Estimate cannot be negative' };
    }
    estimatedAmount = Number((Number(estPaise) / 100).toFixed(2));
  }

  const dueRaw = String(draft.due || '').trim();
  if (dueRaw && !/^\d{4}-\d{2}-\d{2}$/.test(dueRaw)) {
    return { error: 'Enter a valid promised date' };
  }

  const matched = resolveCustomerSelection(custRaw);
  return {
    customerId: matched ? matched.id : null,
    customerName: matched ? matched.name : custRaw,
    itemName: item,
    issueInstructions: issue || null,
    estimatedAmount,
    promisedDate: dueRaw || null
  };
}

async function addRec() {
  if (state.saving) return;

  state.draft.cust = $('#f_cust') ? $('#f_cust').value : state.draft.cust;
  state.draft.item = $('#f_item') ? $('#f_item').value : state.draft.item;
  state.draft.issue = $('#f_issue') ? $('#f_issue').value : state.draft.issue;
  state.draft.est = $('#f_est') ? $('#f_est').value : state.draft.est;
  state.draft.due = $('#f_due') ? $('#f_due').value : state.draft.due;

  const check = validateRepairInput(state.draft);
  if (check.error) {
    toast(check.error, true);
    return;
  }

  state.saving = true;
  R();

  try {
    const saved = await apiFetch(API.repairs, {
      method: 'POST',
      headers: { 'Idempotency-Key': state.draftKey },
      body: JSON.stringify({
        ...check,
        idempotencyKey: state.draftKey
      })
    });
    await loadAllData();
    state.draft = { cust: '', customerId: null, item: '', issue: '', est: '', due: '' };
    state.draftKey = makeIdempotencyKey();
    toast('Repairs: added ' + (saved?.repairNumber ? saved.repairNumber + ' – ' : '') + (saved?.customerName || check.customerName));
  } catch (err) {
    toast(err.message || 'Failed to save repair to PostgreSQL.', true);
  } finally {
    state.saving = false;
    R();
  }
}

async function updateRepairStatus(repairId, nextStatus) {
  if (state.updatingId !== null) return;
  state.updatingId = repairId;
  try {
    const updated = await apiFetch(API.repairStatus(repairId), {
      method: 'PATCH',
      body: JSON.stringify({ status: nextStatus })
    });
    const idx = state.repairs.findIndex(r => r.id === repairId);
    if (idx !== -1 && updated) {
      state.repairs[idx] = updated;
    }
    toast(`Repairs: ${updated?.customerName || 'Repair'} is now ${nextStatus}`);
  } catch (err) {
    toast(err.message || 'Failed to update repair status.', true);
  } finally {
    state.updatingId = null;
    R();
  }
}

function statusClass(status) {
  if (status === REPAIR_STATUSES[REPAIR_STATUSES.length - 1]) return 'c-ok';
  if (REPAIR_STATUSES.indexOf(status) > 0) return 'c-warn';
  return '';
}

function modList() {
  const custList = `<datalist id="rep_cust_dl">${state.customers.map(c => `<option value="${E(formatCustomerOption(c))}">`).join('')}</datalist>`;

  const formCard = `<div class=card><h3>New entry</h3><div class=f>` +
    `<div><label for="f_cust">Customer</label><input id="f_cust" list="rep_cust_dl" inputmode=text value="${E(state.draft.cust)}" oninput="onDraftChange('cust',this.value)" onkeydown="if(event.key==='Enter')addRec()">${custList}</div>` +
    `<div><label for="f_item">Item</label><input id="f_item" inputmode=text value="${E(state.draft.item)}" oninput="onDraftChange('item',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_issue">Issue and instructions</label><input id="f_issue" inputmode=text value="${E(state.draft.issue)}" oninput="onDraftChange('issue',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_est">Estimate (₹)</label><input id="f_est" inputmode=text value="${E(state.draft.est)}" oninput="onDraftChange('est',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_due">Promised date</label><input id="f_due" type=date value="${E(state.draft.due)}" oninput="onDraftChange('due',this.value)"></div>` +
    `<div><label>&nbsp;</label><button class=b type="button" ${state.saving ? 'disabled' : ''} onclick="addRec()">${state.saving ? 'Adding…' : 'Add'}</button></div>` +
    `</div></div>`;

  let listContent;
  if (state.loading) {
    listContent = '<p class="mu">Loading repairs…</p>';
  } else if (state.error && !state.repairs.length) {
    listContent = `<p class="bad">${E(state.error)}</p>`;
  } else if (state.repairs.length) {
    listContent = `<table><tr><th>Customer</th><th>Item</th><th>Issue and instructions</th><th>Estimate</th><th>Promised date</th><th>Status</th></tr>` +
      state.repairs.map(r =>
        `<tr><td>${E(r.customerName)}</td><td>${E(r.itemName)}</td><td>${E(r.issueInstructions || '')}</td><td>${Mdec(r.estimatedAmount)}</td><td>${E(r.promisedDate || '')}</td><td><select class="stt ${statusClass(r.status)}" ${state.updatingId === r.id ? 'disabled' : ''} onchange="updateRepairStatus(${r.id}, this.value)">${REPAIR_STATUSES.map(x => `<option ${x === r.status ? 'selected' : ''}>${E(x)}</option>`).join('')}</select></td></tr>`
      ).join('') +
      '</table>';
  } else {
    listContent = emp('Nothing here yet', 'Add the first entry using the form above.');
  }

  return `<h2>Repairs</h2>${formCard}<div class=card>${listContent}</div>`;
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
  $('#o').innerHTML = '';
}

addEventListener('keydown', e => {
  if (e.key === 'n' && !e.metaKey && !e.ctrlKey && !/INPUT|SELECT|TEXTAREA/.test(document.activeElement.tagName)) {
    location.href = 'new-sale.html';
  }
});

R();
loadInitialData();
