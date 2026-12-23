/* Standalone JavaScript for gold-schemes.html connected to JewelleryOS Spring Boot PostgreSQL API. */
const apiFetch = (path, options = {}, timeoutMs = 15000) => window.JewelleryAuth.apiFetch(path, options, timeoutMs);

const API = {
  me: '/api/auth/me',
  customers: '/api/customers',
  schemes: '/api/schemes',
  schemeById: id => '/api/schemes/' + encodeURIComponent(id),
  schemeInstalments: id => '/api/schemes/' + encodeURIComponent(id) + '/instalments'
};

const pg = 'sch';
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

const formatMoneyDecimal = paise => {
  const n = paise < 0n;
  const a = n ? -paise : paise;
  return (n ? '-' : '') + (a / 100n) + '.' + String(a % 100n).padStart(2, '0');
};

const M = p => {
  const n = p < 0n, a = n ? -p : p, f = a % 100n;
  return (n ? '-' : '') + '₹' + Number(a / 100n).toLocaleString('en-IN') + (f ? '.' + String(f).padStart(2, '0') : '');
};

const Mdec = v => M(P(v, 2));

function makeIdempotencyKey() {
  if (window.crypto && typeof crypto.randomUUID === 'function') {
    return 'sch-' + crypto.randomUUID();
  }
  return 'sch-' + Date.now() + '-' + Math.random().toString(36).slice(2, 10);
}

const state = {
  shopName: 'My Jewellers',
  customers: [],
  schemes: [],
  loading: true,
  saving: false,
  error: '',
  draft: {
    cust: '',
    customerId: null,
    plan: '',
    inst: '',
    paid: '',
    of: ''
  },
  draftKey: makeIdempotencyKey(),
  editModal: null,
  instalmentsModal: null,
  viewModal: null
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

function computePreview(instStr, paidStr, totalStr) {
  const instPaise = /^\d+(\.\d{1,2})?$/.test(String(instStr || '').trim()) ? P(instStr, 2) : 0n;
  const totalInt = /^\d+$/.test(String(totalStr || '').trim()) ? parseInt(totalStr, 10) : 0;
  const paidInt = /^\d+$/.test(String(paidStr || '').trim()) ? parseInt(paidStr, 10) : 0;
  const remInst = Math.max(0, totalInt - paidInt);
  const totalAmt = instPaise * B(Math.max(0, totalInt));
  const paidAmt = instPaise * B(Math.max(0, paidInt));
  const remBal = totalAmt - paidAmt;
  const status = totalInt > 0 && paidInt === totalInt ? 'Completed' : 'Active';
  return { remInst, totalAmt, paidAmt, remBal, status };
}

function onEditChange(field, value) {
  if (!state.editModal) return;
  state.editModal[field] = value;
  if (field === 'cust') {
    const matched = resolveCustomerSelection(value);
    state.editModal.customerId = matched ? matched.id : null;
  }
  if (field === 'inst' || field === 'paid' || field === 'of') {
    const p = computePreview(state.editModal.inst, state.editModal.paid, state.editModal.of);
    if ($('#ed_rem_inst')) $('#ed_rem_inst').textContent = String(p.remInst);
    if ($('#ed_total_amt')) $('#ed_total_amt').textContent = M(p.totalAmt);
    if ($('#ed_paid_amt')) $('#ed_paid_amt').textContent = M(p.paidAmt);
    if ($('#ed_rem_bal')) $('#ed_rem_bal').textContent = M(p.remBal);
    if ($('#ed_status')) $('#ed_status').textContent = p.status;
  }
}

function onInstalmentsChange(value) {
  if (!state.instalmentsModal) return;
  state.instalmentsModal.paid = value;
  const p = computePreview(state.instalmentsModal.inst, value, state.instalmentsModal.of);
  if ($('#ins_rem_inst')) $('#ins_rem_inst').textContent = String(p.remInst);
  if ($('#ins_paid_amt')) $('#ins_paid_amt').textContent = M(p.paidAmt);
  if ($('#ins_rem_bal')) $('#ins_rem_bal').textContent = M(p.remBal);
  if ($('#ins_status')) $('#ins_status').textContent = p.status;
}

function incrementInstalmentDraft() {
  if (!state.instalmentsModal) return;
  const current = parseInt(state.instalmentsModal.paid || '0', 10) || 0;
  const total = parseInt(state.instalmentsModal.of || '0', 10) || 0;
  const next = Math.min(total, current + 1);
  state.instalmentsModal.paid = String(next);
  if ($('#ins_paid')) $('#ins_paid').value = String(next);
  onInstalmentsChange(String(next));
}

async function loadAllData() {
  state.error = '';
  const [custs, schemes] = await Promise.all([
    apiFetch(API.customers + '?includeWalkIn=false'),
    apiFetch(API.schemes)
  ]);
  state.customers = Array.isArray(custs) ? custs : [];
  state.schemes = Array.isArray(schemes) ? schemes : [];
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
    state.error = err.message || 'Failed to load gold schemes from PostgreSQL.';
    toast(state.error, true);
  } finally {
    state.loading = false;
    R();
  }
}

function validateSchemeInput(fields, requirePaid = false) {
  const custRaw = String(fields.cust || '').trim();
  if (!custRaw) {
    return { error: 'Customer is required' };
  }
  if (custRaw.length > 150) {
    return { error: 'Customer name must be at most 150 characters' };
  }

  const planName = String(fields.plan || '').trim();
  if (!planName) {
    return { error: 'Plan name is required' };
  }
  if (planName.length > 200) {
    return { error: 'Plan name must be at most 200 characters' };
  }

  const instRaw = String(fields.inst ?? '').trim();
  if (!instRaw || instRaw.startsWith('-') || !/^\d+(\.\d{1,2})?$/.test(instRaw)) {
    return { error: 'Enter a valid monthly instalment' };
  }
  const instPaise = P(instRaw, 2);
  if (instPaise <= 0n) {
    return { error: 'Monthly instalment must be greater than zero' };
  }

  const totalRaw = String(fields.of ?? '').trim();
  if (!totalRaw || totalRaw.startsWith('-') || !/^\d+$/.test(totalRaw)) {
    return { error: 'Total instalments must be a positive whole number' };
  }
  const totalInstalments = parseInt(totalRaw, 10);
  if (totalInstalments <= 0) {
    return { error: 'Total instalments must be greater than zero' };
  }

  const paidRaw = String(fields.paid ?? '').trim();
  let instalmentsPaid = 0;
  if (paidRaw) {
    if (paidRaw.startsWith('-') || !/^\d+$/.test(paidRaw)) {
      return { error: 'Instalments paid cannot be negative and must be a whole number' };
    }
    instalmentsPaid = parseInt(paidRaw, 10);
  } else if (requirePaid) {
    return { error: 'Instalments paid is required' };
  }

  if (instalmentsPaid < 0) {
    return { error: 'Instalments paid cannot be negative' };
  }
  if (instalmentsPaid > totalInstalments) {
    return { error: 'Instalments paid cannot exceed total instalments' };
  }

  const matched = resolveCustomerSelection(custRaw);
  return {
    customerId: matched ? matched.id : null,
    customerName: matched ? matched.name : custRaw,
    planName,
    monthlyInstalment: formatMoneyDecimal(instPaise),
    instalmentsPaid,
    totalInstalments
  };
}

async function addRec() {
  if (state.saving) return;

  state.draft.cust = $('#f_cust') ? $('#f_cust').value : state.draft.cust;
  state.draft.plan = $('#f_plan') ? $('#f_plan').value : state.draft.plan;
  state.draft.inst = $('#f_inst') ? $('#f_inst').value : state.draft.inst;
  state.draft.paid = $('#f_paid') ? $('#f_paid').value : state.draft.paid;
  state.draft.of = $('#f_of') ? $('#f_of').value : state.draft.of;

  const check = validateSchemeInput(state.draft, false);
  if (check.error) {
    toast(check.error, true);
    return;
  }

  state.saving = true;
  R();

  try {
    const saved = await apiFetch(API.schemes, {
      method: 'POST',
      headers: { 'Idempotency-Key': state.draftKey },
      body: JSON.stringify({
        ...check,
        idempotencyKey: state.draftKey
      })
    });
    await loadAllData();
    state.draft = { cust: '', customerId: null, plan: '', inst: '', paid: '', of: '' };
    state.draftKey = makeIdempotencyKey();
    toast('Gold schemes: added ' + (saved?.schemeNumber ? saved.schemeNumber + ' – ' : '') + (saved?.customerName || check.customerName));
  } catch (err) {
    toast(err.message || 'Failed to save gold scheme to PostgreSQL.', true);
  } finally {
    state.saving = false;
    R();
  }
}

async function openViewModal(schemeId) {
  const cached = state.schemes.find(x => x.id === schemeId) || null;
  state.editModal = null;
  state.instalmentsModal = null;
  state.viewModal = cached;
  R();

  try {
    const fresh = await apiFetch(API.schemeById(schemeId));
    if (fresh && state.viewModal && state.viewModal.id === schemeId) {
      state.viewModal = fresh;
      const idx = state.schemes.findIndex(x => x.id === schemeId);
      if (idx !== -1) state.schemes[idx] = fresh;
      R();
    }
  } catch (err) {
    if (!cached) {
      state.viewModal = null;
      toast(err.message || 'Failed to load scheme details.', true);
      R();
    }
  }
}

function closeViewModal() {
  state.viewModal = null;
  R();
}

function openEditModal(schemeId) {
  const s = state.schemes.find(x => x.id === schemeId);
  if (!s) return;
  state.viewModal = null;
  state.instalmentsModal = null;
  state.editModal = {
    id: s.id,
    schemeNumber: s.schemeNumber,
    cust: s.customerName || '',
    customerId: s.customerId || null,
    plan: s.planName || '',
    inst: formatMoneyDecimal(P(s.monthlyInstalment ?? '0', 2)),
    paid: String(s.instalmentsPaid ?? 0),
    of: String(s.totalInstalments ?? 1)
  };
  R();
}

function closeEditModal() {
  if (state.saving) return;
  state.editModal = null;
  R();
}

async function saveEditScheme() {
  if (!state.editModal || state.saving) return;

  state.editModal.cust = $('#ed_cust') ? $('#ed_cust').value : state.editModal.cust;
  state.editModal.plan = $('#ed_plan') ? $('#ed_plan').value : state.editModal.plan;
  state.editModal.inst = $('#ed_inst') ? $('#ed_inst').value : state.editModal.inst;
  state.editModal.paid = $('#ed_paid') ? $('#ed_paid').value : state.editModal.paid;
  state.editModal.of = $('#ed_of') ? $('#ed_of').value : state.editModal.of;

  const check = validateSchemeInput(state.editModal, true);
  if (check.error) {
    toast(check.error, true);
    return;
  }

  state.saving = true;
  R();

  try {
    const updated = await apiFetch(API.schemeById(state.editModal.id), {
      method: 'PUT',
      body: JSON.stringify(check)
    });
    await loadAllData();
    state.editModal = null;
    toast('Gold scheme ' + (updated?.schemeNumber || '') + ' updated');
  } catch (err) {
    toast(err.message || 'Failed to update gold scheme.', true);
  } finally {
    state.saving = false;
    R();
  }
}

function openInstalmentsModal(schemeId) {
  const s = state.schemes.find(x => x.id === schemeId);
  if (!s) return;
  state.viewModal = null;
  state.editModal = null;
  state.instalmentsModal = {
    id: s.id,
    schemeNumber: s.schemeNumber,
    cust: s.customerName || '',
    plan: s.planName || '',
    inst: formatMoneyDecimal(P(s.monthlyInstalment ?? '0', 2)),
    paid: String(s.instalmentsPaid ?? 0),
    of: String(s.totalInstalments ?? 1)
  };
  R();
}

function closeInstalmentsModal() {
  if (state.saving) return;
  state.instalmentsModal = null;
  R();
}

async function saveInstalments() {
  if (!state.instalmentsModal || state.saving) return;

  const paidRaw = String($('#ins_paid') ? $('#ins_paid').value : state.instalmentsModal.paid).trim();
  const totalInt = parseInt(state.instalmentsModal.of, 10);
  if (!paidRaw || paidRaw.startsWith('-') || !/^\d+$/.test(paidRaw)) {
    toast('Instalments paid cannot be negative and must be a whole number', true);
    return;
  }
  const paidInt = parseInt(paidRaw, 10);
  if (paidInt > totalInt) {
    toast('Instalments paid cannot exceed total instalments', true);
    return;
  }

  state.saving = true;
  R();

  try {
    const updated = await apiFetch(API.schemeInstalments(state.instalmentsModal.id), {
      method: 'PATCH',
      body: JSON.stringify({ instalmentsPaid: paidInt })
    });
    await loadAllData();
    state.instalmentsModal = null;
    toast(`Gold scheme ${updated?.schemeNumber || ''} updated (${updated?.status || ''})`);
  } catch (err) {
    toast(err.message || 'Failed to update instalments paid.', true);
  } finally {
    state.saving = false;
    R();
  }
}

function statusClass(status) {
  return status === 'Completed' ? 'c-ok' : 'c-warn';
}

function viewSchemeModal() {
  const s = state.viewModal;
  if (!s) return '';
  return `<div class=ov><div class=card><h3>Gold scheme ${E(s.schemeNumber || '')}</h3>` +
    `<div class=lg><span>Customer</span><b>${E(s.customerName)}</b></div>` +
    `<div class=lg><span>Plan name</span><span>${E(s.planName)}</span></div>` +
    `<div class=lg><span>Monthly instalment</span><span>${Mdec(s.monthlyInstalment)}</span></div>` +
    `<div class=lg><span>Instalments paid</span><span>${s.instalmentsPaid} of ${s.totalInstalments}</span></div>` +
    `<div class=lg><span>Remaining instalments</span><span>${s.remainingInstalments}</span></div>` +
    `<div class=lg><span>Total scheme amount</span><span>${Mdec(s.totalSchemeAmount)}</span></div>` +
    `<div class=lg><span>Total amount paid</span><span>${Mdec(s.totalPaidAmount)}</span></div>` +
    `<div class=lg><span>Remaining balance</span><b>${Mdec(s.remainingBalance)}</b></div>` +
    `<div class=lg><span>Status</span><span class="chip ${statusClass(s.status)}">${E(s.status)}</span></div>` +
    `<div class=ln></div>` +
    `<button class=b type="button" onclick="openEditModal(${s.id})">Edit</button> ` +
    `<button class=g type="button" onclick="openInstalmentsModal(${s.id})">Update instalments</button> ` +
    `<button class=g type="button" onclick="closeViewModal()">Close</button>` +
    `</div></div>`;
}

function editSchemeForm() {
  const m = state.editModal;
  if (!m) return '';
  const p = computePreview(m.inst, m.paid, m.of);
  return `<div class=ov><div class=card><h3>Edit gold scheme ${E(m.schemeNumber || '')}</h3>` +
    `<div class=f>` +
    `<div><label for="ed_cust">Customer</label><input id="ed_cust" list="sch_cust_dl" value="${E(m.cust)}" oninput="onEditChange('cust',this.value)"></div>` +
    `<div><label for="ed_plan">Plan name</label><input id="ed_plan" value="${E(m.plan)}" oninput="onEditChange('plan',this.value)"></div>` +
    `<div><label for="ed_inst">Monthly instalment (₹)</label><input id="ed_inst" inputmode="decimal" value="${E(m.inst)}" oninput="onEditChange('inst',this.value)"></div>` +
    `<div><label for="ed_paid">Instalments paid</label><input id="ed_paid" inputmode="numeric" value="${E(m.paid)}" oninput="onEditChange('paid',this.value)"></div>` +
    `<div><label for="ed_of">Total instalments</label><input id="ed_of" inputmode="numeric" value="${E(m.of)}" oninput="onEditChange('of',this.value)"></div>` +
    `</div>` +
    `<div class=lg><span>Remaining instalments</span><span id="ed_rem_inst">${p.remInst}</span></div>` +
    `<div class=lg><span>Total scheme amount</span><span id="ed_total_amt">${M(p.totalAmt)}</span></div>` +
    `<div class=lg><span>Total amount paid</span><span id="ed_paid_amt">${M(p.paidAmt)}</span></div>` +
    `<div class=lg><span>Remaining balance</span><b id="ed_rem_bal">${M(p.remBal)}</b></div>` +
    `<div class=lg><span>Status</span><b id="ed_status">${E(p.status)}</b></div>` +
    `<button class=b type="button" ${state.saving ? 'disabled' : ''} onclick="saveEditScheme()">${state.saving ? 'Saving…' : 'Save scheme'}</button> ` +
    `<button class=g type="button" ${state.saving ? 'disabled' : ''} onclick="closeEditModal()">Cancel</button>` +
    `</div></div>`;
}

function updateInstalmentsForm() {
  const m = state.instalmentsModal;
  if (!m) return '';
  const p = computePreview(m.inst, m.paid, m.of);
  return `<div class=ov><div class=card><h3>Update instalments – ${E(m.schemeNumber || '')}</h3>` +
    `<div class=lg><span>Customer</span><b>${E(m.cust)}</b></div>` +
    `<div class=lg><span>Plan name</span><span>${E(m.plan)}</span></div>` +
    `<div class=lg><span>Monthly instalment</span><span>${Mdec(m.inst)}</span></div>` +
    `<div class=lg><span>Total instalments</span><span>${E(m.of)}</span></div>` +
    `<div class=f>` +
    `<div><label for="ins_paid">Instalments paid</label><input id="ins_paid" inputmode="numeric" value="${E(m.paid)}" oninput="onInstalmentsChange(this.value)" onkeydown="if(event.key==='Enter')saveInstalments()"></div>` +
    `<div><label>&nbsp;</label><button class=g type="button" onclick="incrementInstalmentDraft()">+1 instalment</button></div>` +
    `</div>` +
    `<div class=lg><span>Remaining instalments</span><span id="ins_rem_inst">${p.remInst}</span></div>` +
    `<div class=lg><span>Total amount paid</span><span id="ins_paid_amt">${M(p.paidAmt)}</span></div>` +
    `<div class=lg><span>Remaining balance</span><b id="ins_rem_bal">${M(p.remBal)}</b></div>` +
    `<div class=lg><span>Status</span><b id="ins_status">${E(p.status)}</b></div>` +
    `<button class=b type="button" ${state.saving ? 'disabled' : ''} onclick="saveInstalments()">${state.saving ? 'Saving…' : 'Save instalments'}</button> ` +
    `<button class=g type="button" ${state.saving ? 'disabled' : ''} onclick="closeInstalmentsModal()">Cancel</button>` +
    `</div></div>`;
}

function modList() {
  const custList = `<datalist id="sch_cust_dl">${state.customers.map(c => `<option value="${E(formatCustomerOption(c))}">`).join('')}</datalist>`;

  const formCard = `<div class=card><h3>New entry</h3><div class=f>` +
    `<div><label for="f_cust">Customer</label><input id="f_cust" list="sch_cust_dl" inputmode=text value="${E(state.draft.cust)}" oninput="onDraftChange('cust',this.value)" onkeydown="if(event.key==='Enter')addRec()">${custList}</div>` +
    `<div><label for="f_plan">Plan name</label><input id="f_plan" inputmode=text value="${E(state.draft.plan)}" oninput="onDraftChange('plan',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_inst">Monthly instalment (₹)</label><input id="f_inst" inputmode="decimal" value="${E(state.draft.inst)}" oninput="onDraftChange('inst',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_paid">Instalments paid</label><input id="f_paid" inputmode="numeric" value="${E(state.draft.paid)}" oninput="onDraftChange('paid',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_of">Total instalments</label><input id="f_of" inputmode="numeric" value="${E(state.draft.of)}" oninput="onDraftChange('of',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label>&nbsp;</label><button class=b type="button" ${state.saving ? 'disabled' : ''} onclick="addRec()">${state.saving ? 'Adding…' : 'Add'}</button></div>` +
    `</div></div>`;

  let listContent;
  if (state.loading) {
    listContent = '<p class="mu">Loading gold schemes…</p>';
  } else if (state.error && !state.schemes.length) {
    listContent = `<p class="bad">${E(state.error)}</p>`;
  } else if (state.schemes.length) {
    listContent = `<table><tr><th>Customer</th><th>Plan name</th><th class=n>Monthly instalment</th><th class=n>Paid</th><th class=n>Total</th><th class=n>Remaining</th><th class=n>Total scheme</th><th class=n>Total paid</th><th class=n>Remaining balance</th><th>Status</th><th></th></tr>` +
      state.schemes.map(s =>
        `<tr>` +
        `<td>${E(s.customerName)}</td>` +
        `<td>${E(s.planName)}</td>` +
        `<td class=n>${Mdec(s.monthlyInstalment)}</td>` +
        `<td class=n>${s.instalmentsPaid}</td>` +
        `<td class=n>${s.totalInstalments}</td>` +
        `<td class=n>${s.remainingInstalments}</td>` +
        `<td class=n>${Mdec(s.totalSchemeAmount)}</td>` +
        `<td class=n>${Mdec(s.totalPaidAmount)}</td>` +
        `<td class=n>${Mdec(s.remainingBalance)}</td>` +
        `<td><span class="chip ${statusClass(s.status)}">${E(s.status)}</span></td>` +
        `<td>` +
          `<button class=g type="button" onclick="openViewModal(${s.id})">View</button> ` +
          `<button class=g type="button" onclick="openEditModal(${s.id})">Edit</button> ` +
          `<button class=g type="button" onclick="openInstalmentsModal(${s.id})">Update paid</button>` +
        `</td>` +
        `</tr>`
      ).join('') +
      '</table>';
  } else {
    listContent = emp('Nothing here yet', 'Add the first entry using the form above.');
  }

  return `<h2>Gold schemes</h2>${formCard}<div class=card>${listContent}</div>`;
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
  $('#o').innerHTML = state.editModal
    ? editSchemeForm()
    : state.instalmentsModal
      ? updateInstalmentsForm()
      : state.viewModal
        ? viewSchemeModal()
        : '';
}

addEventListener('keydown', e => {
  if (e.key === 'n' && !e.metaKey && !e.ctrlKey && !/INPUT|SELECT|TEXTAREA/.test(document.activeElement.tagName)) {
    location.href = 'new-sale.html';
  }
});

R();
loadInitialData();
