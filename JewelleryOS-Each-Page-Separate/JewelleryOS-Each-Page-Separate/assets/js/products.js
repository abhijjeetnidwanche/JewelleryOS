/* Standalone JavaScript for products.html connected to JewelleryOS Spring Boot PostgreSQL API. */
const API_BASE = window.JewelleryAuth ? window.JewelleryAuth.API_BASE : '';

const API = {
  me: '/api/auth/me',
  rates: '/api/gold-rates/current',
  products: '/api/products',
  productById: id => '/api/products/' + encodeURIComponent(id),
  receiveStock: id => '/api/products/' + encodeURIComponent(id) + '/stock',
  uploadImage: id => '/api/products/' + encodeURIComponent(id) + '/images',
  deleteImage: (id, imgId) => '/api/products/' + encodeURIComponent(id) + '/images/' + encodeURIComponent(imgId),
  syncFirqui: id => '/api/products/' + encodeURIComponent(id) + '/sync-firqui'
};

const AUTH_KEY = 'jewelleryos.jwt.v1';
const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
const ALLOWED_MIME = new Set(['image/jpeg', 'image/png', 'image/webp']);
const pg = 'prods';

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
const Gdec = v => Number(v || 0).toFixed(3) + ' g';

const state = {
  token: sessionStorage.getItem(AUTH_KEY) || '',
  shopName: 'My Jewellers',
  rates: ['22K', '18K', '24K', 'SIL925'],
  products: [],
  query: '',
  loading: true,
  saving: false,
  syncing: false,
  removing: false,
  error: '',
  mod: null,
  removeTarget: null,
  uploadProgress: null // { label, percent }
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
const uploadWithProgress = (path, formData, onProgress) => window.JewelleryAuth.uploadWithProgress(path, formData, onProgress);

async function computeFileHash(file) {
  if (window.crypto && crypto.subtle && typeof file.arrayBuffer === 'function') {
    const buf = await file.arrayBuffer();
    const digest = await crypto.subtle.digest('SHA-256', buf);
    return Array.from(new Uint8Array(digest)).map(b => b.toString(16).padStart(2, '0')).join('');
  }
  return `${file.name}:${file.size}:${file.lastModified}`;
}

function emptySlot() {
  return { existing: null, file: null, previewUrl: '', hash: '', deleted: false };
}

function nextSuggestedSku() {
  const used = new Set(state.products.map(p => String(p.sku || '').toUpperCase()));
  let n = state.products.length + 1;
  while (used.has('JW-' + String(n).padStart(3, '0'))) {
    n++;
  }
  return 'JW-' + String(n).padStart(3, '0');
}

function createModalFromProduct(product) {
  const slots = [emptySlot(), emptySlot(), emptySlot(), emptySlot(), emptySlot()];
  if (product) {
    if (product.mainImage) {
      slots[0] = {
        existing: product.mainImage,
        file: null,
        previewUrl: API_BASE + product.mainImage.url,
        hash: '',
        deleted: false
      };
    }
    (product.referenceImages || []).forEach(img => {
      if (img.sortOrder >= 1 && img.sortOrder <= 4) {
        slots[img.sortOrder] = {
          existing: img,
          file: null,
          previewUrl: API_BASE + img.url,
          hash: '',
          deleted: false
        };
      }
    });
  }
  return {
    id: product ? product.id : null,
    isNew: !product,
    firquiSyncStatus: product ? product.firquiSyncStatus : 'DRAFT',
    firquiProductId: product ? product.firquiProductId : null,
    firquiLastError: product ? product.firquiLastError : null,
    fields: product ? {
      sku: product.sku || '',
      name: product.name || '',
      cat: product.category || '',
      k: product.purityCode || (state.rates[0] || '22K'),
      gross: String(product.grossWeight ?? '0'),
      stone: String(product.stoneWeight ?? '0'),
      sv: String(product.stoneCharges ?? '0'),
      mk: String(product.makingChargePerGram ?? '0'),
      wp: String(product.wastagePercent ?? '0'),
      cost: String(product.costPrice ?? '0'),
      qty: String(product.availableQty ?? '0'),
      ro: String(product.reorderLevel ?? '1')
    } : {
      sku: nextSuggestedSku(),
      name: '',
      cat: '',
      k: state.rates[0] || '22K',
      gross: '0',
      stone: '0',
      sv: '0',
      mk: '0',
      wp: '0',
      cost: '0',
      qty: '1',
      ro: '1'
    },
    slots
  };
}

function revokeModalObjectUrls() {
  if (!state.mod) return;
  state.mod.slots.forEach(s => {
    if (s.file && s.previewUrl && s.previewUrl.startsWith('blob:')) {
      URL.revokeObjectURL(s.previewUrl);
    }
  });
}

function openNewModal() {
  revokeModalObjectUrls();
  state.mod = createModalFromProduct(null);
  state.uploadProgress = null;
  R();
}

function openEditModal(productId) {
  const p = state.products.find(x => x.id === productId);
  if (!p) return;
  revokeModalObjectUrls();
  state.mod = createModalFromProduct(p);
  state.uploadProgress = null;
  R();
}

function closeModal() {
  if (state.saving || state.syncing) return;
  revokeModalObjectUrls();
  state.mod = null;
  state.uploadProgress = null;
  R();
}

function syncModalFieldsFromDom() {
  if (!state.mod) return;
  const f = state.mod.fields;
  ['sku', 'name', 'cat', 'k', 'gross', 'stone', 'sv', 'mk', 'wp', 'cost', 'qty', 'ro'].forEach(id => {
    const el = $('#' + id);
    if (el) f[id] = el.value;
  });
}

function pickImageSlot(slotIndex) {
  syncModalFieldsFromDom();
  const input = $('#img_in_' + slotIndex);
  if (input) input.click();
}

async function onImageSelected(slotIndex, input) {
  if (!state.mod || !input || !input.files || !input.files[0]) return;
  syncModalFieldsFromDom();
  const file = input.files[0];
  input.value = '';

  const mime = (file.type || '').toLowerCase();
  if (!ALLOWED_MIME.has(mime)) {
    toast('Only JPG, PNG, and WebP images are supported.', true);
    return;
  }
  if (file.size <= 0 || file.size > MAX_IMAGE_BYTES) {
    toast('Image must be non-empty and at most 5 MB.', true);
    return;
  }

  let hash = '';
  try {
    hash = await computeFileHash(file);
  } catch (_) {
    hash = `${file.name}:${file.size}:${file.lastModified}`;
  }

  const dupIdx = state.mod.slots.findIndex((s, idx) => idx !== slotIndex && s.file && s.hash === hash);
  if (dupIdx !== -1) {
    toast('This image is already selected in another slot.', true);
    return;
  }

  const slot = state.mod.slots[slotIndex];
  if (slot.file && slot.previewUrl && slot.previewUrl.startsWith('blob:')) {
    URL.revokeObjectURL(slot.previewUrl);
  }
  slot.file = file;
  slot.previewUrl = URL.createObjectURL(file);
  slot.hash = hash;
  slot.deleted = false;
  R();
}

function removeImageSlot(slotIndex) {
  if (!state.mod) return;
  syncModalFieldsFromDom();
  const slot = state.mod.slots[slotIndex];
  if (slot.file && slot.previewUrl && slot.previewUrl.startsWith('blob:')) {
    URL.revokeObjectURL(slot.previewUrl);
  }
  slot.file = null;
  slot.previewUrl = '';
  slot.hash = '';
  slot.deleted = Boolean(slot.existing);
  R();
}

function slotHasImage(slot) {
  return Boolean(slot && (slot.file || (slot.existing && !slot.deleted)));
}

async function loadProducts() {
  const q = state.query.trim();
  const path = q ? API.products + '?q=' + encodeURIComponent(q) : API.products;
  const list = await apiFetch(path);
  state.products = Array.isArray(list) ? list : [];
}

async function loadInitialData() {
  state.loading = true;
  state.error = '';
  R();
  try {
    const [meRes, ratesRes, prodsRes] = await Promise.allSettled([
      apiFetch(API.me),
      apiFetch(API.rates),
      loadProducts()
    ]);
    if (meRes.status === 'fulfilled' && meRes.value?.organization?.name) {
      state.shopName = meRes.value.organization.name;
    }
    if (ratesRes.status === 'fulfilled' && Array.isArray(ratesRes.value) && ratesRes.value.length) {
      state.rates = ratesRes.value.map(r => r.purityCode);
    }
    if (prodsRes.status === 'rejected') {
      throw prodsRes.reason;
    }
  } catch (err) {
    state.error = err.message || 'Failed to load products from PostgreSQL.';
    toast(state.error, true);
  } finally {
    state.loading = false;
    R();
  }
}

async function saveProd() {
  if (!state.mod || state.saving) return;
  syncModalFieldsFromDom();
  const f = state.mod.fields;

  const sku = String(f.sku || '').trim().toUpperCase().replace(/\s+/g, '-');
  const name = String(f.name || '').trim();
  const cat = String(f.cat || '').trim();
  const purityCode = String(f.k || '').trim();
  const gross = parseFloat(f.gross);
  const stone = parseFloat(f.stone || '0');
  const sv = parseFloat(f.sv || '0');
  const mk = parseFloat(f.mk || '0');
  const wp = parseFloat(f.wp || '0');
  const cost = parseFloat(f.cost || '0');
  const qty = parseInt(f.qty, 10);
  const ro = parseInt(f.ro, 10);

  if (!sku || !name) return toast('SKU and item name are required.', true);
  if (!purityCode) return toast('Metal and purity is required.', true);
  if (isNaN(gross) || gross < 0) return toast('Enter a valid gross weight.', true);
  if (isNaN(stone) || stone < 0) return toast('Enter a valid stone weight.', true);
  if (stone > gross) return toast('Stone weight cannot exceed gross weight.', true);
  if (isNaN(sv) || sv < 0 || isNaN(mk) || mk < 0 || isNaN(cost) || cost < 0) {
    return toast('Stone value, making charges, and cost cannot be negative.', true);
  }
  if (isNaN(wp) || wp < 0 || wp > 100) return toast('Wastage percentage must be between 0 and 100.', true);
  if (isNaN(qty) || qty < 0) return toast('Quantity on hand must be 0 or more.', true);
  if (isNaN(ro) || ro < 0) return toast('Reorder point must be 0 or more.', true);

  if (state.mod.isNew && !slotHasImage(state.mod.slots[0])) {
    return toast('Main product image is required before publishing.', true);
  }

  const payload = {
    sku,
    name,
    category: cat || null,
    purityCode,
    grossWeight: Number(gross.toFixed(3)),
    stoneWeight: Number(stone.toFixed(3)),
    stoneCharges: Number(sv.toFixed(2)),
    makingChargePerGram: Number(mk.toFixed(2)),
    wastagePercent: Number(wp.toFixed(2)),
    costPrice: Number(cost.toFixed(2)),
    availableQty: qty,
    reorderLevel: ro
  };

  state.saving = true;
  state.uploadProgress = null;
  R();

  try {
    let saved;
    if (state.mod.id) {
      saved = await apiFetch(API.productById(state.mod.id), {
        method: 'PUT',
        body: JSON.stringify(payload)
      });
    } else {
      saved = await apiFetch(API.products, {
        method: 'POST',
        body: JSON.stringify(payload)
      });
      state.mod.id = saved.id;
      state.mod.isNew = false;
    }

    const deletions = [];
    for (let i = 0; i < state.mod.slots.length; i++) {
      const s = state.mod.slots[i];
      if (s.deleted && s.existing && !s.file) {
        deletions.push({ slot: i, imageId: s.existing.id });
      }
    }
    for (const del of deletions) {
      await apiFetch(API.deleteImage(saved.id, del.imageId), { method: 'DELETE' });
      state.mod.slots[del.slot].existing = null;
      state.mod.slots[del.slot].deleted = false;
    }

    const uploads = [];
    for (let i = 0; i < state.mod.slots.length; i++) {
      const s = state.mod.slots[i];
      if (s.file) uploads.push({ slot: i, file: s.file });
    }

    for (let idx = 0; idx < uploads.length; idx++) {
      const up = uploads[idx];
      const role = up.slot === 0 ? 'MAIN' : 'REFERENCE';
      const fd = new FormData();
      fd.append('role', role);
      fd.append('slot', String(up.slot));
      fd.append('file', up.file);

      state.uploadProgress = {
        label: `Uploading image ${idx + 1} of ${uploads.length}…`,
        percent: 0
      };
      R();

      const uploadedDto = await uploadWithProgress(API.uploadImage(saved.id), fd, pct => {
        if (state.uploadProgress) {
          state.uploadProgress.percent = pct;
          const bar = $('.up-bar');
          const txt = $('.up-txt');
          if (bar) bar.style.width = pct + '%';
          if (txt) txt.textContent = `${state.uploadProgress.label} (${pct}%)`;
        }
      });
      const slotObj = state.mod.slots[up.slot];
      if (slotObj.previewUrl && slotObj.previewUrl.startsWith('blob:')) {
        URL.revokeObjectURL(slotObj.previewUrl);
      }
      slotObj.existing = uploadedDto;
      slotObj.file = null;
      slotObj.previewUrl = API_BASE + uploadedDto.url;
      slotObj.deleted = false;
    }

    const latest = await apiFetch(API.productById(saved.id));
    await loadProducts();
    revokeModalObjectUrls();
    state.mod = null;
    state.uploadProgress = null;

    if (latest.firquiSyncStatus === 'SYNCED') {
      toast(`Item ${latest.sku} saved and synced with Firqui Jewels`);
    } else if (latest.firquiSyncStatus === 'FAILED') {
      toast(`Item ${latest.sku} saved in PostgreSQL (Firqui sync failed — retry from Edit)`, true);
    } else if (latest.firquiSyncStatus === 'PENDING') {
      toast(`Item ${latest.sku} saved in PostgreSQL (Firqui sync pending)`);
    } else {
      toast(`Item ${latest.sku} saved in PostgreSQL`);
    }
  } catch (err) {
    toast(err.message || 'Failed to save product.', true);
    await loadProducts().catch(() => {});
  } finally {
    state.saving = false;
    state.uploadProgress = null;
    R();
  }
}

async function retryFirquiSync(productId) {
  if (state.syncing || state.saving) return;
  syncModalFieldsFromDom();
  state.syncing = true;
  R();
  try {
    const updated = await apiFetch(API.syncFirqui(productId), { method: 'POST' });
    state.mod.firquiSyncStatus = updated.firquiSyncStatus;
    state.mod.firquiProductId = updated.firquiProductId;
    state.mod.firquiLastError = updated.firquiLastError;
    await loadProducts();
    if (updated.firquiSyncStatus === 'SYNCED') {
      toast('Synced with Firqui Jewels');
    } else {
      toast(updated.firquiLastError || ('Firqui status: ' + updated.firquiSyncStatus), updated.firquiSyncStatus === 'FAILED');
    }
  } catch (err) {
    toast(err.message || 'Firqui sync failed', true);
  } finally {
    state.syncing = false;
    R();
  }
}

function confirmRemove(productId) {
  if (state.saving || state.syncing || state.removing) return;
  const p = state.products.find(x => x.id === productId);
  if (!p) return;
  state.removeTarget = p;
  R();
}

function cancelRemove() {
  if (state.removing) return;
  state.removeTarget = null;
  R();
}

async function executeRemove() {
  if (state.removing || !state.removeTarget) return;
  const target = state.removeTarget;
  state.removing = true;
  R();
  try {
    const res = await apiFetch(API.productById(target.id), { method: 'DELETE' });
    await loadProducts();
    state.removeTarget = null;
    if (res && res.firquiSyncStatus === 'REMOVED') {
      toast(`Item ${target.sku} removed`);
    } else if (res && res.firquiSyncStatus === 'REMOVAL_FAILED') {
      toast(`Item ${target.sku} removed from JewelleryOS (Firqui unpublish failed — retry queued)`, true);
    } else {
      toast(`Item ${target.sku} removed from JewelleryOS (Firqui unpublish pending)`);
    }
  } catch (err) {
    toast(err.message || 'Failed to remove product.', true);
    await loadProducts().catch(() => {});
  } finally {
    state.removing = false;
    R();
  }
}

async function stock(productId) {
  const input = $('#s_' + productId);
  const n = parseInt(input ? input.value : '0', 10) || 0;
  if (n < 1) return toast('Enter a quantity to receive', true);
  try {
    const updated = await apiFetch(API.receiveStock(productId), {
      method: 'POST',
      body: JSON.stringify({ quantity: n })
    });
    await loadProducts();
    toast(`${n} × ${updated.sku} received`);
    R();
  } catch (err) {
    toast(err.message || 'Failed to receive stock', true);
  }
}

const low = p => p.availableQty > 0 && p.availableQty <= p.reorderLevel;
const out = p => p.availableQty <= 0;

function prods() {
  const lowCount = state.products.filter(low).length;
  const outCount = state.products.filter(out).length;
  const header = `<h2>Products and services</h2><div class=tiles><div>Low stock<b>${lowCount}</b></div><div>Out of stock<b>${outCount}</b></div><div>Items<b>${state.products.length}</b></div></div>`;

  let body;
  if (state.loading) {
    body = '<p class="mu">Loading products…</p>';
  } else if (state.error && !state.products.length) {
    body = `<p class="bad">${E(state.error)}</p>`;
  } else {
    body = `<table><tr><th>SKU</th><th>Item</th><th>Purity</th><th class=n>Net wt</th><th class=n>On hand</th><th class=n>Reorder</th><th class=n>Price each</th><th>Receive stock</th><th></th></tr>` +
      state.products.map(p =>
        `<tr><td><b>${E(p.sku)}</b></td><td><span class="sw ${p.purityCode && p.purityCode[0] === 'S' ? 's' : ''}"></span>${E(p.name)}</td><td>${E(p.purityCode)}</td><td class=n>${Gdec(p.netWeight)}</td><td class=n>${p.availableQty} ${out(p) ? '<span class="chip c-bad">Out</span>' : low(p) ? '<span class="chip c-warn">Low</span>' : ''}</td><td class=n>${p.reorderLevel}</td><td class=n>${Mdec(p.sellingPrice)}</td><td><input id="s_${p.id}" type=number min=1 placeholder="Qty"> <button class=g type="button" onclick="stock(${p.id})">Add</button></td><td><button class=g type="button" onclick="openEditModal(${p.id})">Edit</button> <button class=g type="button" onclick="confirmRemove(${p.id})">Remove</button></td></tr>`
      ).join('') +
      '</table>';
  }

  return `${header}<div class=card><div class=f><input id=q placeholder="Search by SKU or name" value="${E(state.query)}" oninput="state.query=this.value" onchange="loadProducts().then(R).catch(e=>toast(e.message,true))"><button class=b type="button" onclick="openNewModal()">New item</button></div>${body}</div>`;
}

const inp = (id, l, v, t) => `<div><label for="${id}">${l}</label><input id="${id}" value="${E(v)}" ${t || ''}></div>`;

function renderSlotControls(slotIndex, label) {
  const slot = state.mod.slots[slotIndex];
  const hasImg = slotHasImage(slot);
  return `
    <div class=img-box>${hasImg ? `<img src="${E(slot.previewUrl)}" alt="${E(label)}">` : `<span>No image</span>`}</div>
    <input type="file" id="img_in_${slotIndex}" accept="image/jpeg,image/png,image/webp" style="display:none" onchange="onImageSelected(${slotIndex}, this)">
    <div class=img-act>
      <button class=g type="button" ${state.saving ? 'disabled' : ''} onclick="pickImageSlot(${slotIndex})">${hasImg ? 'Replace' : (slotIndex === 0 ? 'Upload main image' : 'Upload')}</button>
      ${hasImg ? `<button class=g type="button" ${state.saving ? 'disabled' : ''} onclick="removeImageSlot(${slotIndex})">Remove</button>` : ''}
    </div>`;
}

function removeDialog() {
  const p = state.removeTarget;
  return `<div class=ov><div class=card><h3>Remove product</h3>
    <p>Remove <b>${E(p.sku)}</b> — ${E(p.name)}?</p>
    <p class=mu>This removes the product from the active JewelleryOS list and New Sale selection, and unpublishes it from Firqui Jewels. Historical sales, invoices, and inventory movements are preserved.</p>
    <button class=b type="button" ${state.removing ? 'disabled' : ''} onclick="executeRemove()">${state.removing ? 'Removing…' : 'Remove product'}</button>
    <button class=g type="button" ${state.removing ? 'disabled' : ''} onclick="cancelRemove()">Cancel</button>
  </div></div>`;
}

function prodForm() {
  const m = state.mod;
  const f = m.fields;
  const rateOptions = state.rates.includes(f.k) ? state.rates : [f.k, ...state.rates].filter(Boolean);
  const syncStatus = m.firquiSyncStatus || 'DRAFT';
  const syncChipCls = syncStatus === 'SYNCED' ? 'c-ok' : syncStatus === 'FAILED' ? 'c-bad' : syncStatus === 'PENDING' ? 'c-warn' : '';

  return `<div class=ov><div class=card id=pf><h3>${m.isNew ? 'New item' : 'Edit item'}</h3>
    ${!m.isNew ? `<div class=sync-row><span>Firqui Jewels sync: <span class="chip ${syncChipCls}">${E(syncStatus)}</span>${m.firquiLastError ? ` <span class=mu>${E(m.firquiLastError)}</span>` : ''}</span>${syncStatus !== 'DRAFT' ? `<button class=g type="button" ${state.syncing || state.saving ? 'disabled' : ''} onclick="retryFirquiSync(${m.id})">${state.syncing ? 'Syncing…' : 'Sync to Firqui'}</button>` : ''}</div>` : ''}
    <div class=f>${inp('sku', 'SKU', f.sku)}${inp('name', 'Item name', f.name)}${inp('cat', 'Category', f.cat)}
      <div><label for=k>Metal and purity</label><select id=k>${rateOptions.map(k => `<option ${k === f.k ? 'selected' : ''}>${E(k)}</option>`).join('')}</select></div>
      ${inp('gross', 'Gross weight (g)', f.gross)}${inp('stone', 'Stone weight (g)', f.stone)}${inp('sv', 'Stone value (₹)', f.sv)}${inp('mk', 'Making (₹ per g)', f.mk)}${inp('wp', 'Wastage (%)', f.wp)}${inp('cost', 'Your cost (₹)', f.cost)}${inp('qty', 'Quantity on hand', f.qty)}${inp('ro', 'Reorder point', f.ro)}
    </div>
    <div class=ln></div>
    <div class=img-sec>
      <h4>Main product image <span class="bad">*</span></h4>
      <p class=img-sub>Primary image for Firqui Jewels listing &amp; product page (JPG, PNG, WebP • max 5 MB).</p>
      <div class=img-main>
        ${renderSlotControls(0, 'Main product image')}
      </div>
      <h4>Reference images (up to 4)</h4>
      <p class=img-sub>Additional gallery images shown in order 1–4 on Firqui Jewels.</p>
      <div class=img-grid>
        ${[1, 2, 3, 4].map(idx => `<div class=img-slot><div class=mu style="font-size:12px">Reference ${idx}</div>${renderSlotControls(idx, 'Reference image ' + idx)}</div>`).join('')}
      </div>
    </div>
    ${state.uploadProgress ? `<div class=up-prog><div class="up-txt mu" style="font-size:12px">${E(state.uploadProgress.label)} (${state.uploadProgress.percent}%)</div><div class=up-track><div class=up-bar style="width:${state.uploadProgress.percent}%"></div></div></div>` : ''}
    <button class=b type="button" ${state.saving ? 'disabled' : ''} onclick="saveProd()">${state.saving ? 'Saving…' : 'Save item'}</button> <button class=g type="button" ${state.saving ? 'disabled' : ''} onclick="closeModal()">Cancel</button>
  </div></div>`;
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
  $('#app').innerHTML = prods();
  $('#o').innerHTML = state.mod ? prodForm() : state.removeTarget ? removeDialog() : '';
}

addEventListener('keydown', e => {
  if (e.key === 'n' && !e.metaKey && !e.ctrlKey && !/INPUT|SELECT|TEXTAREA/.test(document.activeElement.tagName)) {
    location.href = 'new-sale.html';
  }
});

R();
loadInitialData();
