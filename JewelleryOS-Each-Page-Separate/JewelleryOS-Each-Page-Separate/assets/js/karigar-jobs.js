/* Standalone JavaScript for karigar-jobs.html connected to JewelleryOS Spring Boot PostgreSQL API. */
const apiFetch = (path, options = {}, timeoutMs = 15000) => window.JewelleryAuth.apiFetch(path, options, timeoutMs);

const API = {
  me: '/api/auth/me',
  jobs: '/api/karigar/jobs',
  jobById: id => '/api/karigar/jobs/' + encodeURIComponent(id),
  jobReceived: id => '/api/karigar/jobs/' + encodeURIComponent(id) + '/received',
  jobStatus: id => '/api/karigar/jobs/' + encodeURIComponent(id) + '/status',
  jobComplete: id => '/api/karigar/jobs/' + encodeURIComponent(id) + '/complete'
};

const pg = 'kar';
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

const formatWeightDecimal = mg => {
  const n = mg < 0n;
  const a = n ? -mg : mg;
  return (n ? '-' : '') + (a / 1000n) + '.' + String(a % 1000n).padStart(3, '0');
};

const Gdec = v => formatWeightDecimal(P(v, 3)) + ' g';

function makeIdempotencyKey() {
  if (window.crypto && typeof crypto.randomUUID === 'function') {
    return 'kar-' + crypto.randomUUID();
  }
  return 'kar-' + Date.now() + '-' + Math.random().toString(36).slice(2, 10);
}

const JOB_STATUSES = ['Issued', 'In work', 'Received', 'Completed', 'Closed'];

const state = {
  shopName: 'My Jewellers',
  jobs: [],
  loading: true,
  saving: false,
  updatingId: null,
  error: '',
  draft: {
    kar: '',
    design: '',
    iss: '',
    rec: '',
    due: ''
  },
  draftKey: makeIdempotencyKey(),
  editModal: null,
  receiveModal: null,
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

function onDraftChange(field, value) {
  state.draft[field] = value;
  state.draftKey = makeIdempotencyKey();
}

function onEditChange(field, value) {
  if (!state.editModal) return;
  state.editModal[field] = value;
  if (field === 'iss' || field === 'rec') {
    const remEl = $('#ed_rem');
    if (remEl) {
      const issMg = P(state.editModal.iss || '0', 3);
      const recMg = P(state.editModal.rec || '0', 3);
      remEl.textContent = formatWeightDecimal(issMg - recMg) + ' g';
    }
  }
}

function onReceiveChange(value) {
  if (!state.receiveModal) return;
  state.receiveModal.rec = value;
  const remEl = $('#rec_rem');
  if (remEl) {
    const issMg = P(state.receiveModal.iss || '0', 3);
    const recMg = P(value || '0', 3);
    remEl.textContent = formatWeightDecimal(issMg - recMg) + ' g';
  }
}

async function loadJobs() {
  state.error = '';
  const jobs = await apiFetch(API.jobs);
  state.jobs = Array.isArray(jobs) ? jobs : [];
}

async function loadInitialData() {
  state.loading = true;
  state.error = '';
  R();
  try {
    const [meResult, jobsResult] = await Promise.allSettled([
      apiFetch(API.me),
      loadJobs()
    ]);
    if (meResult.status === 'fulfilled' && meResult.value?.organization?.name) {
      state.shopName = meResult.value.organization.name;
    }
    if (jobsResult.status === 'rejected') {
      throw jobsResult.reason;
    }
  } catch (err) {
    state.error = err.message || 'Failed to load karigar jobs from PostgreSQL.';
    toast(state.error, true);
  } finally {
    state.loading = false;
    R();
  }
}

function validateWeightField(raw, label, required) {
  const trimmed = String(raw ?? '').trim();
  if (!trimmed) {
    if (required) {
      return { error: label + ' is required' };
    }
    return { value: '0.000', mg: 0n };
  }
  if (trimmed.startsWith('-')) {
    return { error: label + ' cannot be negative' };
  }
  if (!/^\d+(\.\d{1,3})?$/.test(trimmed)) {
    return { error: 'Enter a valid weight in grams for ' + label.toLowerCase() + ' (up to 3 decimals)' };
  }
  const mg = P(trimmed, 3);
  if (mg < 0n) {
    return { error: label + ' cannot be negative' };
  }
  return { value: formatWeightDecimal(mg), mg };
}

function validateJobInput(fields, requireReceived = false) {
  const karigarName = String(fields.kar || '').trim();
  if (!karigarName) {
    return { error: 'Karigar is required' };
  }
  if (karigarName.length > 150) {
    return { error: 'Karigar name must be at most 150 characters' };
  }

  const design = String(fields.design || '').trim();
  if (!design) {
    return { error: 'Design is required' };
  }
  if (design.length > 300) {
    return { error: 'Design must be at most 300 characters' };
  }

  const issCheck = validateWeightField(fields.iss, 'Metal issued (g)', true);
  if (issCheck.error) return { error: issCheck.error };

  const recCheck = validateWeightField(fields.rec, 'Received back (g)', requireReceived);
  if (recCheck.error) return { error: recCheck.error };

  const dueRaw = String(fields.due || '').trim();
  if (dueRaw && !/^\d{4}-\d{2}-\d{2}$/.test(dueRaw)) {
    return { error: 'Enter a valid due date' };
  }

  return {
    karigarName,
    design,
    metalIssued: issCheck.value,
    metalReceived: recCheck.value,
    dueDate: dueRaw || null
  };
}

async function addRec() {
  if (state.saving) return;

  state.draft.kar = $('#f_kar') ? $('#f_kar').value : state.draft.kar;
  state.draft.design = $('#f_design') ? $('#f_design').value : state.draft.design;
  state.draft.iss = $('#f_iss') ? $('#f_iss').value : state.draft.iss;
  state.draft.rec = $('#f_rec') ? $('#f_rec').value : state.draft.rec;
  state.draft.due = $('#f_due') ? $('#f_due').value : state.draft.due;

  const check = validateJobInput(state.draft, false);
  if (check.error) {
    toast(check.error, true);
    return;
  }

  state.saving = true;
  R();

  try {
    const saved = await apiFetch(API.jobs, {
      method: 'POST',
      headers: { 'Idempotency-Key': state.draftKey },
      body: JSON.stringify({
        ...check,
        idempotencyKey: state.draftKey
      })
    });
    await loadJobs();
    state.draft = { kar: '', design: '', iss: '', rec: '', due: '' };
    state.draftKey = makeIdempotencyKey();
    toast('Karigar jobs: added ' + (saved?.jobNumber ? saved.jobNumber + ' – ' : '') + (saved?.karigarName || check.karigarName));
  } catch (err) {
    toast(err.message || 'Failed to save karigar job to PostgreSQL.', true);
  } finally {
    state.saving = false;
    R();
  }
}

async function openViewModal(jobId) {
  const cached = state.jobs.find(x => x.id === jobId) || null;
  state.editModal = null;
  state.receiveModal = null;
  state.viewModal = cached;
  R();

  try {
    const fresh = await apiFetch(API.jobById(jobId));
    if (fresh && state.viewModal && state.viewModal.id === jobId) {
      state.viewModal = fresh;
      const idx = state.jobs.findIndex(x => x.id === jobId);
      if (idx !== -1) state.jobs[idx] = fresh;
      R();
    }
  } catch (err) {
    if (!cached) {
      state.viewModal = null;
      toast(err.message || 'Failed to load job details.', true);
      R();
    }
  }
}

function closeViewModal() {
  state.viewModal = null;
  R();
}

function openEditModal(jobId) {
  const j = state.jobs.find(x => x.id === jobId);
  if (!j) return;
  state.viewModal = null;
  state.receiveModal = null;
  state.editModal = {
    id: j.id,
    jobNumber: j.jobNumber,
    kar: j.karigarName || '',
    design: j.design || '',
    iss: formatWeightDecimal(P(j.metalIssued ?? '0', 3)),
    rec: formatWeightDecimal(P(j.metalReceived ?? '0', 3)),
    due: j.dueDate || '',
    status: j.status || JOB_STATUSES[0]
  };
  R();
}

function closeEditModal() {
  if (state.saving) return;
  state.editModal = null;
  R();
}

async function saveEditJob() {
  if (!state.editModal || state.saving) return;

  state.editModal.kar = $('#ed_kar') ? $('#ed_kar').value : state.editModal.kar;
  state.editModal.design = $('#ed_design') ? $('#ed_design').value : state.editModal.design;
  state.editModal.iss = $('#ed_iss') ? $('#ed_iss').value : state.editModal.iss;
  state.editModal.rec = $('#ed_rec') ? $('#ed_rec').value : state.editModal.rec;
  state.editModal.due = $('#ed_due') ? $('#ed_due').value : state.editModal.due;
  state.editModal.status = $('#ed_status') ? $('#ed_status').value : state.editModal.status;

  const check = validateJobInput(state.editModal, true);
  if (check.error) {
    toast(check.error, true);
    return;
  }

  state.saving = true;
  R();

  try {
    const updated = await apiFetch(API.jobById(state.editModal.id), {
      method: 'PUT',
      body: JSON.stringify({
        ...check,
        status: state.editModal.status
      })
    });
    await loadJobs();
    state.editModal = null;
    toast('Karigar job ' + (updated?.jobNumber || '') + ' updated');
  } catch (err) {
    toast(err.message || 'Failed to update karigar job.', true);
  } finally {
    state.saving = false;
    R();
  }
}

function openReceiveModal(jobId) {
  const j = state.jobs.find(x => x.id === jobId);
  if (!j) return;
  state.viewModal = null;
  state.editModal = null;
  state.receiveModal = {
    id: j.id,
    jobNumber: j.jobNumber,
    kar: j.karigarName || '',
    design: j.design || '',
    iss: formatWeightDecimal(P(j.metalIssued ?? '0', 3)),
    rec: formatWeightDecimal(P(j.metalReceived ?? '0', 3))
  };
  R();
}

function closeReceiveModal() {
  if (state.saving) return;
  state.receiveModal = null;
  R();
}

async function saveReceivedMetal() {
  if (!state.receiveModal || state.saving) return;

  const rawRec = $('#rec_val') ? $('#rec_val').value : state.receiveModal.rec;
  state.receiveModal.rec = rawRec;
  const check = validateWeightField(rawRec, 'Received back (g)', true);
  if (check.error) {
    toast(check.error, true);
    return;
  }

  state.saving = true;
  R();

  try {
    const updated = await apiFetch(API.jobReceived(state.receiveModal.id), {
      method: 'PATCH',
      body: JSON.stringify({ metalReceived: check.value })
    });
    await loadJobs();
    state.receiveModal = null;
    toast('Received metal updated for ' + (updated?.jobNumber || 'job'));
  } catch (err) {
    toast(err.message || 'Failed to update received metal weight.', true);
  } finally {
    state.saving = false;
    R();
  }
}

async function updateJobStatus(jobId, nextStatus) {
  if (state.updatingId !== null) return;
  state.updatingId = jobId;
  try {
    const updated = await apiFetch(API.jobStatus(jobId), {
      method: 'PATCH',
      body: JSON.stringify({ status: nextStatus })
    });
    const idx = state.jobs.findIndex(j => j.id === jobId);
    if (idx !== -1 && updated) {
      state.jobs[idx] = updated;
    }
    toast(`Karigar jobs: ${updated?.karigarName || 'Job'} is now ${nextStatus}`);
  } catch (err) {
    toast(err.message || 'Failed to update job status.', true);
  } finally {
    state.updatingId = null;
    R();
  }
}

async function markJobCompleted(jobId) {
  if (state.updatingId !== null || state.saving) return;
  state.updatingId = jobId;
  R();
  try {
    const updated = await apiFetch(API.jobComplete(jobId), {
      method: 'PATCH'
    });
    const idx = state.jobs.findIndex(j => j.id === jobId);
    if (idx !== -1 && updated) {
      state.jobs[idx] = updated;
    }
    if (state.viewModal && state.viewModal.id === jobId && updated) {
      state.viewModal = updated;
    }
    toast(`Karigar job ${updated?.jobNumber || ''} marked as Completed`);
  } catch (err) {
    toast(err.message || 'Failed to mark job as completed.', true);
  } finally {
    state.updatingId = null;
    R();
  }
}

function statusClass(status) {
  if (status === 'Completed' || status === 'Closed') return 'c-ok';
  if (JOB_STATUSES.indexOf(status) > 0) return 'c-warn';
  return '';
}

function viewJobModal() {
  const j = state.viewModal;
  if (!j) return '';
  const isDone = j.status === 'Completed' || j.status === 'Closed';
  return `<div class=ov><div class=card><h3>Karigar job ${E(j.jobNumber || '')}</h3>` +
    `<div class=lg><span>Karigar</span><b>${E(j.karigarName)}</b></div>` +
    `<div class=lg><span>Design</span><span>${E(j.design)}</span></div>` +
    `<div class=lg><span>Metal issued</span><span>${Gdec(j.metalIssued)}</span></div>` +
    `<div class=lg><span>Received back</span><span>${Gdec(j.metalReceived)}</span></div>` +
    `<div class=lg><span>Remaining metal</span><b>${Gdec(j.remainingMetal)}</b></div>` +
    `<div class=lg><span>Due date</span><span>${E(j.dueDate || '—')}</span></div>` +
    `<div class=lg><span>Status</span><span class="chip ${statusClass(j.status)}">${E(j.status)}</span></div>` +
    `<div class=ln></div>` +
    `<button class=b type="button" onclick="openEditModal(${j.id})">Edit</button> ` +
    `<button class=g type="button" onclick="openReceiveModal(${j.id})">Update received</button> ` +
    (isDone ? '' : `<button class=g type="button" ${state.updatingId === j.id ? 'disabled' : ''} onclick="markJobCompleted(${j.id})">Mark completed</button> `) +
    `<button class=g type="button" onclick="closeViewModal()">Close</button>` +
    `</div></div>`;
}

function editJobForm() {
  const m = state.editModal;
  if (!m) return '';
  const remMg = P(m.iss || '0', 3) - P(m.rec || '0', 3);
  return `<div class=ov><div class=card><h3>Edit karigar job ${E(m.jobNumber || '')}</h3>` +
    `<div class=f>` +
    `<div><label for="ed_kar">Karigar</label><input id="ed_kar" value="${E(m.kar)}" oninput="onEditChange('kar',this.value)"></div>` +
    `<div><label for="ed_design">Design</label><input id="ed_design" value="${E(m.design)}" oninput="onEditChange('design',this.value)"></div>` +
    `<div><label for="ed_iss">Metal issued (g)</label><input id="ed_iss" inputmode="decimal" value="${E(m.iss)}" oninput="onEditChange('iss',this.value)"></div>` +
    `<div><label for="ed_rec">Received back (g)</label><input id="ed_rec" inputmode="decimal" value="${E(m.rec)}" oninput="onEditChange('rec',this.value)"></div>` +
    `<div><label for="ed_due">Due date</label><input id="ed_due" type=date value="${E(m.due)}" oninput="onEditChange('due',this.value)"></div>` +
    `<div><label for="ed_status">Status</label><select id="ed_status" onchange="onEditChange('status',this.value)">${JOB_STATUSES.map(x => `<option ${x === m.status ? 'selected' : ''}>${E(x)}</option>`).join('')}</select></div>` +
    `</div>` +
    `<div class=lg><span>Remaining metal</span><b id="ed_rem">${formatWeightDecimal(remMg)} g</b></div>` +
    `<button class=b type="button" ${state.saving ? 'disabled' : ''} onclick="saveEditJob()">${state.saving ? 'Saving…' : 'Save job'}</button> ` +
    `<button class=g type="button" ${state.saving ? 'disabled' : ''} onclick="closeEditModal()">Cancel</button>` +
    `</div></div>`;
}

function receiveMetalForm() {
  const m = state.receiveModal;
  if (!m) return '';
  const remMg = P(m.iss || '0', 3) - P(m.rec || '0', 3);
  return `<div class=ov><div class=card><h3>Update received metal – ${E(m.jobNumber || '')}</h3>` +
    `<div class=lg><span>Karigar</span><b>${E(m.kar)}</b></div>` +
    `<div class=lg><span>Design</span><span>${E(m.design)}</span></div>` +
    `<div class=lg><span>Metal issued</span><span>${formatWeightDecimal(P(m.iss || '0', 3))} g</span></div>` +
    `<div class=f>` +
    `<div><label for="rec_val">Received back (g)</label><input id="rec_val" inputmode="decimal" value="${E(m.rec)}" oninput="onReceiveChange(this.value)" onkeydown="if(event.key==='Enter')saveReceivedMetal()"></div>` +
    `</div>` +
    `<div class=lg><span>Remaining metal</span><b id="rec_rem">${formatWeightDecimal(remMg)} g</b></div>` +
    `<button class=b type="button" ${state.saving ? 'disabled' : ''} onclick="saveReceivedMetal()">${state.saving ? 'Saving…' : 'Save weight'}</button> ` +
    `<button class=g type="button" ${state.saving ? 'disabled' : ''} onclick="closeReceiveModal()">Cancel</button>` +
    `</div></div>`;
}

function modList() {
  const formCard = `<div class=card><h3>New entry</h3><div class=f>` +
    `<div><label for="f_kar">Karigar</label><input id="f_kar" inputmode=text value="${E(state.draft.kar)}" oninput="onDraftChange('kar',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_design">Design</label><input id="f_design" inputmode=text value="${E(state.draft.design)}" oninput="onDraftChange('design',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_iss">Metal issued (g)</label><input id="f_iss" inputmode="decimal" value="${E(state.draft.iss)}" oninput="onDraftChange('iss',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_rec">Received back (g)</label><input id="f_rec" inputmode="decimal" value="${E(state.draft.rec)}" oninput="onDraftChange('rec',this.value)" onkeydown="if(event.key==='Enter')addRec()"></div>` +
    `<div><label for="f_due">Due date</label><input id="f_due" type=date value="${E(state.draft.due)}" oninput="onDraftChange('due',this.value)"></div>` +
    `<div><label>&nbsp;</label><button class=b type="button" ${state.saving ? 'disabled' : ''} onclick="addRec()">${state.saving ? 'Adding…' : 'Add'}</button></div>` +
    `</div></div>`;

  let listContent;
  if (state.loading) {
    listContent = '<p class="mu">Loading karigar jobs…</p>';
  } else if (state.error && !state.jobs.length) {
    listContent = `<p class="bad">${E(state.error)}</p>`;
  } else if (state.jobs.length) {
    listContent = `<table><tr><th>Karigar</th><th>Design</th><th class=n>Metal issued</th><th class=n>Received back</th><th>Due date</th><th class=n>Remaining metal</th><th>Status</th><th></th></tr>` +
      state.jobs.map(j => {
        const isDone = j.status === 'Completed' || j.status === 'Closed';
        return `<tr>` +
          `<td>${E(j.karigarName)}</td>` +
          `<td>${E(j.design)}</td>` +
          `<td class=n>${Gdec(j.metalIssued)}</td>` +
          `<td class=n>${Gdec(j.metalReceived)}</td>` +
          `<td>${E(j.dueDate || '')}</td>` +
          `<td class=n>${Gdec(j.remainingMetal)}</td>` +
          `<td><select class="stt ${statusClass(j.status)}" ${state.updatingId === j.id ? 'disabled' : ''} onchange="updateJobStatus(${j.id}, this.value)">${JOB_STATUSES.map(x => `<option ${x === j.status ? 'selected' : ''}>${E(x)}</option>`).join('')}</select></td>` +
          `<td>` +
            `<button class=g type="button" onclick="openViewModal(${j.id})">View</button> ` +
            `<button class=g type="button" onclick="openEditModal(${j.id})">Edit</button> ` +
            `<button class=g type="button" onclick="openReceiveModal(${j.id})">Receive</button>` +
            (isDone ? '' : ` <button class=g type="button" ${state.updatingId === j.id ? 'disabled' : ''} onclick="markJobCompleted(${j.id})">Complete</button>`) +
          `</td>` +
          `</tr>`;
      }).join('') +
      '</table>';
  } else {
    listContent = emp('Nothing here yet', 'Add the first entry using the form above.');
  }

  return `<h2>Karigar jobs</h2>${formCard}<div class=card>${listContent}</div>`;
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
    ? editJobForm()
    : state.receiveModal
      ? receiveMetalForm()
      : state.viewModal
        ? viewJobModal()
        : '';
}

addEventListener('keydown', e => {
  if (e.key === 'n' && !e.metaKey && !e.ctrlKey && !/INPUT|SELECT|TEXTAREA/.test(document.activeElement.tagName)) {
    location.href = 'new-sale.html';
  }
});

R();
loadInitialData();
