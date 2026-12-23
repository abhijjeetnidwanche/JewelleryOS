/* Standalone JavaScript for suppliers.html connected to JewelleryOS Spring Boot PostgreSQL API. */
const API_BASE = window.JewelleryAuth ? window.JewelleryAuth.API_BASE : '';

const API = {
  me: '/api/auth/me',
  suppliers: '/api/suppliers',
  supplierPayment: id => '/api/suppliers/' + encodeURIComponent(id) + '/payments'
};

const AUTH_KEY = 'jewelleryos.jwt.v1';
const pg = 'sup';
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
    return 'sup-' + crypto.randomUUID();
  }
  return 'sup-' + Date.now() + '-' + Math.random().toString(36).slice(2, 10);
}

const state = {
  token: sessionStorage.getItem(AUTH_KEY) || '',
  shopName: 'My Jewellers',
  suppliers: [],
  loading: true,
  saving: false,
  payingId: null,
  error: '',
  draftName: '',
  draftPhone: '',
  draftGstin: '',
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

function validateSupplierInput(rawName, rawPhone, rawGstin) {
  const name = String(rawName || '').trim();
  const phoneRaw = String(rawPhone || '').trim();
  const gstinRaw = String(rawGstin || '').trim().toUpperCase();

  if (!name) return { error: 'Enter a supplier name.' };
  if (name.length > 150) return { error: 'Supplier name must be at most 150 characters.' };

  let phone = null;
  if (phoneRaw) {
    let cleaned = phoneRaw.replace(/[\s\-()]+/g, '');
    if (/^\+91\d{10}$/.test(cleaned)) cleaned = cleaned.slice(3);
    else if (/^0\d{10}$/.test(cleaned)) cleaned = cleaned.slice(1);
    if (!/^\+?[0-9]{8,15}$/.test(cleaned)) {
      return { error: 'Enter a valid 8 to 15 digit phone number.' };
    }
    phone = cleaned;
  }

  let gstin = null;
  if (gstinRaw) {
    if (!/^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/.test(gstinRaw)) {
      return { error: 'GSTIN must be a valid 15-character GSTIN (e.g. 27AABCM1234F1Z5).' };
    }
    gstin = gstinRaw;
  }

  return { name, phone, gstin };
}

function onDraftChange(field, value) {
  state[field] = value;
  state.draftKey = makeIdempotencyKey();
}

async function loadSuppliers() {
  state.error = '';
  const list = await apiFetch(API.suppliers);
  state.suppliers = Array.isArray(list) ? list : [];
}

async function loadInitialData() {
  state.loading = true;
  state.error = '';
  R();
  try {
    const [meResult, supResult] = await Promise.allSettled([
      apiFetch(API.me),
      loadSuppliers()
    ]);
    if (meResult.status === 'fulfilled' && meResult.value?.organization?.name) {
      state.shopName = meResult.value.organization.name;
    }
    if (supResult.status === 'rejected') {
      throw supResult.reason;
    }
  } catch (err) {
    state.error = err.message || 'Failed to load suppliers from PostgreSQL.';
    toast(state.error, true);
  } finally {
    state.loading = false;
    R();
  }
}

async function addSup() {
  if (state.saving) return;

  const rawName = $('#sn2') ? $('#sn2').value : state.draftName;
  const rawPhone = $('#sph') ? $('#sph').value : state.draftPhone;
  const rawGstin = $('#sgs') ? $('#sgs').value : state.draftGstin;
  state.draftName = rawName;
  state.draftPhone = rawPhone;
  state.draftGstin = rawGstin;

  const check = validateSupplierInput(rawName, rawPhone, rawGstin);
  if (check.error) {
    toast(check.error, true);
    return;
  }

  state.saving = true;
  R();

  try {
    const created = await apiFetch(API.suppliers, {
      method: 'POST',
      headers: { 'Idempotency-Key': state.draftKey },
      body: JSON.stringify({
        name: check.name,
        phone: check.phone,
        gstin: check.gstin,
        idempotencyKey: state.draftKey
      })
    });
    await loadSuppliers();
    state.draftName = '';
    state.draftPhone = '';
    state.draftGstin = '';
    state.draftKey = makeIdempotencyKey();
    toast('Supplier ' + (created?.name || check.name) + ' added');
  } catch (err) {
    toast(err.message || 'Failed to save supplier to database.', true);
  } finally {
    state.saving = false;
    R();
  }
}

async function paySup(supplierId) {
  if (state.payingId !== null) return;
  const input = $('#sp_' + supplierId);
  const raw = input ? input.value.trim() : '';
  const amountPaise = P(raw, 2);
  if (!raw || amountPaise <= 0n) {
    toast('Enter an amount', true);
    return;
  }

  state.payingId = supplierId;
  R();

  try {
    const updated = await apiFetch(API.supplierPayment(supplierId), {
      method: 'POST',
      body: JSON.stringify({ amount: Number((Number(amountPaise) / 100).toFixed(2)) })
    });
    await loadSuppliers();
    toast(Mdec(amountPaise) + ' paid to ' + (updated?.name || 'supplier'));
  } catch (err) {
    toast(err.message || 'Failed to record supplier payment.', true);
  } finally {
    state.payingId = null;
    R();
  }
}

const inp = (id, l, v, t) => `<div><label for="${id}">${l}</label><input id="${id}" value="${E(v)}" ${t || ''}></div>`;

function sup() {
  const formCard = `<div class=card><div class=f>${inp('sn2', 'Name', state.draftName, 'oninput="onDraftChange(\'draftName\',this.value)" onkeydown="if(event.key===\'Enter\')addSup()"')}${inp('sph', 'Phone', state.draftPhone, 'inputmode="tel" oninput="onDraftChange(\'draftPhone\',this.value)" onkeydown="if(event.key===\'Enter\')addSup()"')}${inp('sgs', 'GSTIN', state.draftGstin, 'oninput="onDraftChange(\'draftGstin\',this.value)" onkeydown="if(event.key===\'Enter\')addSup()"')}<div><label>&nbsp;</label><button class=b type="button" ${state.saving ? 'disabled' : ''} onclick="addSup()">${state.saving ? 'Adding…' : 'Add supplier'}</button></div></div></div>`;

  let listContent;
  if (state.loading) {
    listContent = '<p class="mu">Loading suppliers…</p>';
  } else if (state.error && !state.suppliers.length) {
    listContent = `<p class="bad">${E(state.error)}</p>`;
  } else if (state.suppliers.length) {
    listContent = `<table><tr><th>Name</th><th>Phone</th><th>GSTIN</th><th class=n>You owe</th><th>Record payment</th></tr>` +
      state.suppliers.map(s => {
        const duePaise = P(s.balanceDue, 2);
        const isPaying = state.payingId === s.id;
        return `<tr><td>${E(s.name)}</td><td>${E(s.phone || '')}</td><td>${E(s.gstin || '')}</td><td class="n ${duePaise > 0n ? 'bad' : ''}">${Mdec(s.balanceDue)}</td><td><input id="sp_${s.id}" type=number min=0 step="0.01" placeholder="₹" onkeydown="if(event.key==='Enter')paySup(${s.id})"> <button class=g type="button" ${isPaying ? 'disabled' : ''} onclick="paySup(${s.id})">${isPaying ? 'Saving…' : 'Pay'}</button></td></tr>`;
      }).join('') +
      '</table>';
  } else {
    listContent = emp('No suppliers yet', 'Add the people you buy gold and jewellery from.');
  }

  return `<h2>Suppliers</h2>${formCard}<div class=card>${listContent}</div>`;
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
  $('#app').innerHTML = sup();
  $('#o').innerHTML = '';
}

addEventListener('keydown', e => {
  if (e.key === 'n' && !e.metaKey && !e.ctrlKey && !/INPUT|SELECT|TEXTAREA/.test(document.activeElement.tagName)) {
    location.href = 'new-sale.html';
  }
});

R();
loadInitialData();
