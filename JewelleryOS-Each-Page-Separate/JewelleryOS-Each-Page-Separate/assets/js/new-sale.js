/* Standalone JavaScript for new-sale.html connected to JewelleryOS Spring Boot API.
   Money arithmetic uses BigInt paise (scale 2) and weights use BigInt mg (scale 3);
   backend BigDecimal values are the authoritative source of truth on save. */
const API_BASE = window.JewelleryAuth ? window.JewelleryAuth.API_BASE : '';

const API = {
  login: '/api/auth/login',
  me: '/api/auth/me',
  customers: '/api/customers',
  customerSearch: '/api/customers/search',
  items: '/api/inventory/items',
  itemSearch: '/api/inventory/items/search',
  itemBySku: sku => '/api/inventory/items/sku/' + encodeURIComponent(sku),
  currentRates: '/api/gold-rates/current',
  sales: '/api/sales',
  invoiceById: id => '/api/invoices/' + encodeURIComponent(id),
  invoiceByNumber: no => '/api/invoices/number/' + encodeURIComponent(no),
  invoicePdf: id => '/api/invoices/' + encodeURIComponent(id) + '/pdf',
  payments: '/api/payments'
};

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
const div = (a, b) => {
  const q = a / b;
  return (a % b) * 2n >= b ? q + 1n : q;
};
const M = p => {
  const n = p < 0n, a = n ? -p : p, f = a % 100n;
  return (n ? '-' : '') + '₹' + Number(a / 100n).toLocaleString('en-IN') + (f ? '.' + String(f).padStart(2, '0') : '');
};
const Mdec = v => M(P(v, 2));
const G = m => (Number(m) / 1000).toFixed(3) + ' g';
const nr = p => {
  const neg = p < 0n, a = neg ? -p : p;
  const whole = a / 100n, frac = a % 100n;
  return (neg ? '-' : '') + whole + (frac ? '.' + String(frac).padStart(2, '0').replace(/0+$/, '') : '');
};
const Q = n => P(n, 2);

const AUTH_KEY = 'jewelleryos.jwt.v1';
const pg = 'new';

const state = {
  token: sessionStorage.getItem(AUTH_KEY) || '',
  user: null,
  org: null,
  shopName: 'JewelleryOS',
  gstPct: 300n,
  rates: {},
  customers: [],
  products: [],
  loading: false,
  saving: false,
  error: '',
  modal: null, // null | 'login' | 'new-customer' | 'lookup-invoice'
  modalError: '',
  modalBusy: false,
  invoice: null,
  invoiceBusy: false,
  custSearchTimer: null
};

function newUuid() {
  if (crypto && typeof crypto.randomUUID === 'function') return crypto.randomUUID();
  return 'sale-' + Date.now() + '-' + Math.random().toString(36).slice(2, 10);
}

const makeDraft = () => ({
  customerId: null,
  custText: '',
  lines: [],
  disc: '0',
  mode: 'CASH',
  paid: null,
  payRef: '',
  ogOn: false,
  og: { g: '10', d: '0', t: '916', r: '2', test: 'XRF / Touchstone Verified' },
  idempotencyKey: newUuid()
});

let D = makeDraft();

function toast(m, isError = false) {
  const t = $('#t');
  t.innerHTML = (isError ? '<span style="color:var(--bad);font-weight:700">!</span> ' : ico('ck')) + E(m);
  t.style.display = 'flex';
  t.classList.remove('in');
  void t.offsetWidth;
  t.classList.add('in');
  clearTimeout(toast.h);
  toast.h = setTimeout(() => (t.style.display = 'none'), 3500);
}

const apiFetch = (path, options = {}, timeoutMs = 15000) => window.JewelleryAuth.apiFetch(path, options, timeoutMs);

function getRatePaise(purityCode) {
  const r = state.rates[String(purityCode || '').toUpperCase()];
  return r ? P(r.ratePerGram, 2) : 0n;
}

function calcLine(p, discBp) {
  const rate = p.goldRate ? P(p.goldRate, 2) : getRatePaise(p.purityCode);
  const gross = P(p.grossWeight, 3);
  const stoneWt = P(p.stoneWeight, 3);
  const net = gross - stoneWt;
  const mk = P(p.makingChargePerGram, 2);
  const wastPct = Q(p.wastagePercent);
  const sv = P(p.stoneCharges, 2);
  const add = P(p.additionalCharges || 0, 2);
  const gstBp = p.applicableTaxPercent != null ? Q(p.applicableTaxPercent) : state.gstPct;

  const metal = div(net * rate, 1000n);
  const making = div(net * mk, 1000n);
  const wast = div(metal * wastPct, 10000n);
  const sub = metal + making + wast + sv + add;
  const disc = div(sub * discBp, 10000n);
  const taxable = sub - disc;
  const tax = div(taxable * gstBp, 10000n);
  const raw = taxable + tax;
  const total = div(raw, 100n) * 100n;
  return { rate, net, metal, making, wast, stone: sv, disc, tax, round: total - raw, total };
}

function calcOg() {
  const o = D.og;
  const gross = P(o.g, 3);
  const ded = P(o.d, 3);
  const net = gross > ded ? gross - ded : 0n;
  const touch = B(Math.max(0, Math.min(1000, parseInt(o.t, 10) || 0)));
  const fine = div(net * touch, 1000n);
  const rate24K = getRatePaise('24K');
  const val = div(fine * rate24K, 1000n);
  const refBp = Q(o.r);
  const finalVal = val - div(val * refBp, 10000n);
  return { net, fine, rate24K, val: finalVal > 0n ? finalVal : 0n };
}

function computedLines() {
  const discBp = Q(D.disc);
  return D.lines.map(l => ({ p: l.product, q: l.q, c: calcLine(l.product, discBp) }));
}

function selectedCustomer() {
  if (D.customerId) {
    return state.customers.find(c => c.id === D.customerId) || null;
  }
  return null;
}

function syncCustomerFromInput(val) {
  D.custText = val;
  const trimmed = val.trim().toLowerCase();
  if (!trimmed || trimmed === 'walk-in customer') {
    D.customerId = null;
    render();
    return;
  }
  const match = state.customers.find(c =>
    formatCustomerOption(c).toLowerCase() === trimmed ||
    c.name.toLowerCase() === trimmed ||
    (c.mobile && c.mobile.toLowerCase() === trimmed)
  );
  D.customerId = match ? match.id : null;
  render();
}

function onCustomerTyping(val) {
  D.custText = val;
  const trimmed = val.trim().toLowerCase();
  const match = state.customers.find(c =>
    formatCustomerOption(c).toLowerCase() === trimmed ||
    c.name.toLowerCase() === trimmed ||
    (c.mobile && c.mobile.toLowerCase() === trimmed)
  );
  D.customerId = match ? match.id : null;
  clearTimeout(state.custSearchTimer);
  state.custSearchTimer = setTimeout(async () => {
    if (!trimmed) return;
    try {
      const results = await apiFetch(API.customerSearch + '?q=' + encodeURIComponent(val.trim()));
      const byId = new Map(state.customers.map(c => [c.id, c]));
      results.forEach(c => byId.set(c.id, c));
      state.customers = Array.from(byId.values());
      const dl = $('#cl');
      if (dl) {
        dl.innerHTML = state.customers.map(c => `<option value="${E(formatCustomerOption(c))}">`).join('');
      }
    } catch (_) {}
  }, 220);
}

function formatCustomerOption(c) {
  if (c.walkIn) return c.name;
  return c.mobile ? `${c.name} — ${c.mobile}` : c.name;
}

async function addLineBySku(rawVal) {
  const code = String(rawVal || '').trim();
  if (!code) return;
  state.error = '';
  try {
    const product = await apiFetch(API.itemBySku(code));
    if (!product || product.availableQty < 1) {
      toast(`${product ? product.sku : code} is out of stock`, true);
      return;
    }
    const existing = D.lines.find(l => l.product.sku === product.sku);
    if (existing) {
      existing.product = product;
      if (existing.q >= product.availableQty) {
        toast(`Only ${product.availableQty} available for ${product.sku}`, true);
        return;
      }
      existing.q++;
    } else {
      D.lines.push({ product, q: 1 });
    }
    const ai = $('#ai');
    if (ai) ai.value = '';
    render();
    setTimeout(() => $('#ai')?.focus(), 0);
  } catch (err) {
    toast(err.message || ('No item with SKU ' + code), true);
  }
}

function updateLineQty(index, rawQty) {
  const line = D.lines[index];
  if (!line) return;
  const max = line.product.availableQty;
  let q = parseInt(rawQty, 10);
  if (!q || q < 1) q = 1;
  if (q > max) {
    q = max;
    toast(`${line.product.sku}: only ${max} in stock`, true);
  }
  line.q = q;
  render();
}

function removeLine(index) {
  D.lines.splice(index, 1);
  render();
}

function validateBeforeSave(L, net, paid) {
  if (!L.length) return 'Add at least one item before saving the sale.';
  const discNum = parseFloat(D.disc || '0');
  if (isNaN(discNum) || discNum < 0 || discNum > 100) {
    return 'Discount percentage must be between 0 and 100.';
  }
  if (D.custText.trim() && D.custText.trim().toLowerCase() !== 'walk-in customer' && !D.customerId) {
    return 'Select an existing customer from the list, leave blank for Walk-in customer, or click + New to add this customer.';
  }
  for (const l of L) {
    if (l.q < 1 || l.q > l.p.availableQty) {
      return `${l.p.sku}: only ${l.p.availableQty} available in stock.`;
    }
  }
  if (D.ogOn) {
    const gw = parseFloat(D.og.g || '0');
    const dw = parseFloat(D.og.d || '0');
    const t = parseInt(D.og.t, 10);
    const r = parseFloat(D.og.r || '0');
    if (isNaN(gw) || gw <= 0) return 'Old gold gross weight must be greater than 0.';
    if (isNaN(dw) || dw < 0 || dw > gw) return 'Old gold deduction weight cannot exceed gross weight.';
    if (isNaN(t) || t < 1 || t > 1000) return 'Old gold touch must be between 1 and 1000.';
    if (isNaN(r) || r < 0 || r > 100) return 'Old gold refining deduction % must be between 0 and 100.';
  }
  if (paid < 0n) return 'Amount received cannot be negative.';
  if (net > 0n && paid > net) return 'Amount received cannot exceed the net payable total.';
  if (net <= 0n && paid > 0n) return 'Old gold credit already covers the invoice total; amount received must be 0.';
  return null;
}

async function saveSale() {
  if (state.saving) return;
  const L = computedLines();
  const tot = L.reduce((a, l) => a + l.c.total * B(l.q), 0n);
  const ex = D.ogOn ? calcOg().val : 0n;
  const net = tot - ex;
  const paid = D.paid === null ? (net > 0n ? net : 0n) : P(D.paid, 2);

  const errMsg = validateBeforeSave(L, net, paid);
  if (errMsg) {
    state.error = errMsg;
    toast(errMsg, true);
    render();
    return;
  }

  const cust = selectedCustomer();
  const payload = {
    customerId: cust && !cust.walkIn ? cust.id : null,
    walkInCustomer: !cust || cust.walkIn,
    items: L.map(l => ({ productId: l.p.id, sku: l.p.sku, quantity: l.q })),
    discountPercent: Number(parseFloat(D.disc || '0').toFixed(2)),
    additionalCharges: 0,
    interstate: false,
    paymentMethod: D.mode,
    amountReceived: Number((Number(paid) / 100).toFixed(2)),
    paymentReference: D.payRef.trim() || null,
    oldGoldExchange: D.ogOn ? {
      customerId: cust && !cust.walkIn ? cust.id : null,
      grossWeight: Number(parseFloat(D.og.g).toFixed(3)),
      stoneWeight: Number(parseFloat(D.og.d || '0').toFixed(3)),
      purityTouch: parseInt(D.og.t, 10),
      deductionPercent: Number(parseFloat(D.og.r || '0').toFixed(2)),
      testingResult: (D.og.test || '').trim() || 'XRF / Touchstone Verified'
    } : null,
    idempotencyKey: D.idempotencyKey
  };

  state.saving = true;
  state.error = '';
  render();

  try {
    const res = await apiFetch(API.sales, {
      method: 'POST',
      headers: { 'Idempotency-Key': D.idempotencyKey },
      body: JSON.stringify(payload)
    });
    state.invoice = res.invoice;
    D = makeDraft();
    history.replaceState(null, '', '?invoice=' + encodeURIComponent(res.invoice.invoiceNumber));
    toast('Invoice ' + res.invoice.invoiceNumber + ' saved');
    await Promise.all([loadCustomers(), loadProducts()]);
  } catch (err) {
    state.error = err.message || 'Could not save sale. Draft preserved.';
    toast(state.error, true);
  } finally {
    state.saving = false;
    render();
  }
}

async function submitNewCustomer(ev) {
  if (ev) ev.preventDefault();
  if (state.modalBusy) return;
  const name = ($('#nc_name')?.value || '').trim();
  const mobile = ($('#nc_mob')?.value || '').trim();
  const email = ($('#nc_email')?.value || '').trim();
  const address = ($('#nc_addr')?.value || '').trim();
  const gstin = ($('#nc_gst')?.value || '').trim().toUpperCase();

  if (!name) {
    state.modalError = 'Customer name is required.';
    render();
    return;
  }
  state.modalBusy = true;
  state.modalError = '';
  render();
  try {
    const created = await apiFetch(API.customers, {
      method: 'POST',
      body: JSON.stringify({
        name,
        mobile: mobile || null,
        email: email || null,
        address: address || null,
        gstin: gstin || null
      })
    });
    state.customers.push(created);
    D.customerId = created.id;
    D.custText = formatCustomerOption(created);
    state.modal = null;
    toast('Customer ' + created.name + ' added');
  } catch (err) {
    state.modalError = err.message || 'Failed to add customer';
  } finally {
    state.modalBusy = false;
    render();
  }
}

async function lookupInvoiceByNumber(ev) {
  if (ev) ev.preventDefault();
  if (state.modalBusy) return;
  const no = ($('#lk_inv')?.value || '').trim();
  if (!no) {
    state.modalError = 'Enter an invoice number (e.g. INV-0001).';
    render();
    return;
  }
  state.modalBusy = true;
  state.modalError = '';
  render();
  try {
    const inv = await apiFetch(API.invoiceByNumber(no));
    state.invoice = inv;
    state.modal = null;
    history.replaceState(null, '', '?invoice=' + encodeURIComponent(inv.invoiceNumber));
  } catch (err) {
    state.modalError = err.message || 'Invoice not found';
  } finally {
    state.modalBusy = false;
    render();
  }
}

async function downloadInvoicePdf(invoice) {
  if (!invoice || state.invoiceBusy) return;
  state.invoiceBusy = true;
  render();
  try {
    const res = await apiFetch(API.invoicePdf(invoice.id), { rawResponse: true });
    const blob = await res.blob();
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = invoice.invoiceNumber + '.pdf';
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    toast('Downloaded ' + invoice.invoiceNumber + '.pdf');
  } catch (err) {
    toast(err.message || 'Failed to download PDF', true);
  } finally {
    state.invoiceBusy = false;
    render();
  }
}

async function collectInvoicePayment(invoiceId) {
  const amtStr = ($('#inv_pay_amt')?.value || '').trim();
  const method = $('#inv_pay_mode')?.value || 'CASH';
  const ref = ($('#inv_pay_ref')?.value || '').trim();
  const amt = parseFloat(amtStr);
  if (!amt || amt <= 0) {
    toast('Enter a valid payment amount', true);
    return;
  }
  state.invoiceBusy = true;
  render();
  try {
    await apiFetch(API.payments, {
      method: 'POST',
      body: JSON.stringify({
        invoiceId,
        paymentMethod: method,
        amount: Number(amt.toFixed(2)),
        referenceNumber: ref || null
      })
    });
    state.invoice = await apiFetch(API.invoiceById(invoiceId));
    await loadCustomers();
    toast('Payment recorded');
  } catch (err) {
    toast(err.message || 'Payment failed', true);
  } finally {
    state.invoiceBusy = false;
    render();
  }
}

function closeInvoice() {
  state.invoice = null;
  history.replaceState(null, '', location.pathname);
  render();
}

function applyUserInfo(user) {
  state.user = user;
  state.org = user.organization;
  if (user.organization) {
    state.shopName = user.organization.name || 'JewelleryOS';
    state.gstPct = Q(user.organization.gstRatePct ?? 3);
  }
}

async function loadCustomers() {
  state.customers = await apiFetch(API.customers);
}

async function loadProducts() {
  state.products = await apiFetch(API.items);
}

async function loadRates() {
  const list = await apiFetch(API.currentRates);
  const map = {};
  list.forEach(r => { map[String(r.purityCode).toUpperCase()] = r; });
  state.rates = map;
}

async function loadInitialData() {
  state.loading = true;
  state.error = '';
  render();
  try {
    const me = await apiFetch(API.me);
    applyUserInfo(me);
    await Promise.all([loadCustomers(), loadProducts(), loadRates()]);
    const invParam = new URLSearchParams(location.search).get('invoice');
    if (invParam) {
      try {
        state.invoice = await apiFetch(API.invoiceByNumber(invParam));
      } catch (err) {
        toast(err.message || ('Could not open invoice ' + invParam), true);
      }
    }
  } catch (err) {
    state.error = err.message || 'Failed to connect to backend API.';
  } finally {
    state.loading = false;
    render();
  }
}

const inp = (id, l, v, t) => `<div><label for="${id}">${l}</label><input id="${id}" value="${E(v)}" ${t || ''}></div>`;

function renderSale() {
  const L = computedLines();
  const tot = L.reduce((a, l) => a + l.c.total * B(l.q), 0n);
  const o = calcOg();
  const ex = D.ogOn ? o.val : 0n;
  const net = tot - ex;
  const paid = D.paid === null ? (net > 0n ? net : 0n) : P(D.paid, 2);
  const cust = selectedCustomer();
  const dueAfter = net - paid;
  const rate24Info = state.rates['24K'] ? ` · 24K: ${Mdec(state.rates['24K'].ratePerGram)}/g` : '';

  return `
    <div class="hd">
      <div>
        <h2>New sale</h2>
        ${state.org ? `<p class="mu">${E(state.org.name || state.shopName)}${state.org.branchName ? ' · ' + E(state.org.branchName) : ''}${rate24Info}</p>` : ''}
      </div>
      <div class="btn-row" style="margin-top:0">
        <button class="g" type="button" onclick="state.modal='lookup-invoice';state.modalError='';render()">Open invoice</button>
      </div>
    </div>
    ${state.error ? `<div class="err-box">${E(state.error)}</div>` : ''}
    <div class="card">
      <div class="f">
        <div>
          <label for="cu">Customer</label>
          <div class="cu-row">
            <input id="cu" list="cl" value="${E(D.custText)}" placeholder="Walk-in customer (type name or mobile)"
              oninput="onCustomerTyping(this.value)" onchange="syncCustomerFromInput(this.value)">
            <button class="g" type="button" onclick="state.modal='new-customer';state.modalError='';render()">+ New</button>
          </div>
          <datalist id="cl">${state.customers.map(c => `<option value="${E(formatCustomerOption(c))}">`).join('')}</datalist>
          ${cust ? `<div class="sub-note">${cust.walkIn ? 'Walk-in billing' : `${cust.mobile ? 'Ph: ' + E(cust.mobile) : 'No mobile'}${cust.gstin ? ' · GSTIN: ' + E(cust.gstin) : ''} · Outstanding: ${Mdec(cust.balance)}`}</div>` : ''}
        </div>
        <div>
          <label for="ai">Add item by SKU</label>
          <input id="ai" list="dl" placeholder="Type or scan SKU / barcode, press Enter"
            onkeydown="if(event.key==='Enter'){event.preventDefault();addLineBySku(this.value)}">
          <datalist id="dl">${state.products.filter(p => p.availableQty > 0).map(p => `<option value="${E(p.sku)}">${E(p.name)} (${E(p.purityCode)}, ${p.availableQty} left)</option>`).join('')}</datalist>
        </div>
      </div>
      <table>
        <tr><th>SKU</th><th>Item</th><th class="n">Net wt</th><th class="n">Price each</th><th>Qty</th><th class="n">Amount</th><th></th></tr>
        ${L.map((l, i) => `
          <tr>
            <td><b>${E(l.p.sku)}</b><div class="sub-note">${E(l.p.purityCode)}</div></td>
            <td>${E(l.p.name)}<div class="sub-note">${l.p.grossWeight}g gross · ${l.p.stoneWeight}g stone</div></td>
            <td class="n">${G(l.c.net)}</td>
            <td class="n">${M(l.c.total)}</td>
            <td><input type="number" min="1" max="${l.p.availableQty}" value="${l.q}" onchange="updateLineQty(${i}, this.value)"> <span class="mu">of ${l.p.availableQty}</span></td>
            <td class="n">${M(l.c.total * B(l.q))}</td>
            <td><button class="g" type="button" onclick="removeLine(${i})">Remove</button></td>
          </tr>`).join('')}
      </table>
      ${L.length ? '' : `<p class="mu">${state.loading ? 'Loading inventory from PostgreSQL…' : 'No items yet. Type a SKU or scan a barcode above and press Enter.'}</p>`}
    </div>
    <div class="card">
      <div class="f">
        ${inp('ds', 'Discount (%)', D.disc, 'onchange="D.disc=this.value;render()"')}
        <div>
          <label for="pm">Payment method</label>
          <select id="pm" onchange="D.mode=this.value">
            ${[['CASH', 'Cash'], ['UPI', 'UPI'], ['CARD', 'Card'], ['BANK_TRANSFER', 'Bank transfer'], ['OTHER', 'Other']]
              .map(([val, lbl]) => `<option value="${val}" ${D.mode === val ? 'selected' : ''}>${lbl}</option>`).join('')}
          </select>
        </div>
        ${inp('pa', 'Amount received (₹)', D.paid === null ? nr(paid) : D.paid, 'onchange="D.paid=this.value;render()"')}
        ${inp('pr', 'Payment reference / Txn ID', D.payRef, 'placeholder="Optional" onchange="D.payRef=this.value"')}
      </div>
      <label><input type="checkbox" style="width:auto" ${D.ogOn ? 'checked' : ''} onchange="D.ogOn=this.checked;render()"> Customer is exchanging old gold</label>
      ${D.ogOn ? `
        <div class="f">
          ${inp('og_g', 'Old gold gross weight (g)', D.og.g, 'onchange="D.og.g=this.value;D.paid=null;render()"')}
          ${inp('og_d', 'Stone / deduction (g)', D.og.d, 'onchange="D.og.d=this.value;D.paid=null;render()"')}
          ${inp('og_t', 'Purity touch (per 1000)', D.og.t, 'onchange="D.og.t=this.value;D.paid=null;render()"')}
          ${inp('og_r', 'Refining deduction (%)', D.og.r, 'onchange="D.og.r=this.value;D.paid=null;render()"')}
          ${inp('og_test', 'Testing result', D.og.test, 'onchange="D.og.test=this.value"')}
        </div>
        <div class="lg"><span>Net gold weight</span><span>${G(o.net)}</span></div>
        <div class="lg"><span>Fine gold weight</span><span>${G(o.fine)}</span></div>
        <div class="lg"><span>Exchange credit at today's 24K rate (${M(o.rate24K)}/g)</span><b>${M(o.val)}</b></div>
      ` : ''}
      <div class="ln"></div>
      <div class="lg"><span>Invoice total</span><span>${M(tot)}</span></div>
      ${D.ogOn ? `<div class="lg"><span>Old-gold credit</span><span>−${M(ex)}</span></div>` : ''}
      <div class="lg"><span>Balance due after payment</span><span class="${dueAfter > 0n ? 'bad' : 'ok'}">${M(dueAfter)}</span></div>
      <div class="tot">${M(net)}</div>
      <div class="btn-row">
        <button class="b" type="button" ${state.saving ? 'disabled' : ''} onclick="saveSale()">${state.saving ? 'Saving invoice…' : 'Save and view invoice'}</button>
        <button class="g" type="button" ${state.saving ? 'disabled' : ''} onclick="D=makeDraft();state.error='';render()">Clear</button>
      </div>
    </div>`;
}

function renderNewCustomerModal() {
  return `<div class="ov"><form class="card" style="max-width:560px" onsubmit="submitNewCustomer(event)">
    <h3>Add new customer</h3>
    ${state.modalError ? `<div class="err-box">${E(state.modalError)}</div>` : ''}
    <div class="f">
      ${inp('nc_name', 'Customer name *', D.custText && D.custText.toLowerCase() !== 'walk-in customer' ? D.custText : '', 'required')}
      ${inp('nc_mob', 'Mobile number', '', 'placeholder="10-digit mobile"')}
      ${inp('nc_email', 'Email', '', 'type="email" placeholder="Optional"')}
      ${inp('nc_gst', 'GSTIN', '', 'placeholder="15-char GSTIN (optional)"')}
      <div style="grid-column:1/-1"><label for="nc_addr">Address</label><input id="nc_addr" placeholder="Optional"></div>
    </div>
    <div class="btn-row">
      <button class="b" type="submit" ${state.modalBusy ? 'disabled' : ''}>${state.modalBusy ? 'Saving…' : 'Save customer'}</button>
      <button class="g" type="button" onclick="state.modal=null;render()">Cancel</button>
    </div>
  </form></div>`;
}

function renderLookupModal() {
  return `<div class="ov"><form class="card" style="max-width:440px" onsubmit="lookupInvoiceByNumber(event)">
    <h3>Reopen invoice</h3>
    ${state.modalError ? `<div class="err-box">${E(state.modalError)}</div>` : ''}
    <div class="f" style="grid-template-columns:1fr">
      ${inp('lk_inv', 'Invoice number', '', 'placeholder="e.g. INV-0001" required')}
    </div>
    <div class="btn-row">
      <button class="b" type="submit" ${state.modalBusy ? 'disabled' : ''}>${state.modalBusy ? 'Loading…' : 'Open invoice'}</button>
      <button class="g" type="button" onclick="state.modal=null;render()">Cancel</button>
    </div>
  </form></div>`;
}

function renderInvoiceModal() {
  const inv = state.invoice;
  if (!inv) return '';
  const dt = new Date(inv.issuedAt);
  const dateStr = dt.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
  const timeStr = dt.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' });
  const statusCls = inv.paymentStatus === 'PAID' ? 'c-ok' : inv.paymentStatus === 'PARTIALLY_PAID' ? 'c-warn' : 'c-bad';
  const duePos = P(inv.balanceDue, 2) > 0n;

  return `<div class="ov"><div class="card inv-a4">
    <div class="inv-brand">
      <div>
        <h2>${E(inv.businessName)}</h2>
        ${inv.branchName ? `<div class="sub-note" style="margin:0"><b>Branch:</b> ${E(inv.branchName)}</div>` : ''}
        ${inv.businessAddress ? `<div class="mu">${E(inv.businessAddress)}</div>` : ''}
        <div class="mu">${[inv.businessPhone ? 'Ph: ' + E(inv.businessPhone) : '', inv.businessEmail ? E(inv.businessEmail) : '', inv.businessGstin ? 'GSTIN: ' + E(inv.businessGstin) : ''].filter(Boolean).join(' · ')}</div>
      </div>
      <div class="inv-meta">
        <span class="mu">TAX INVOICE</span>
        <span class="inv-no">${E(inv.invoiceNumber)}</span>
        <div>${E(dateStr)} · ${E(timeStr)}</div>
        <div style="margin-top:4px"><span class="chip ${statusCls}">${E(inv.paymentStatus)}</span></div>
      </div>
    </div>

    <div class="inv-boxes">
      <div class="inv-box">
        <h4>Billed to</h4>
        <b>${E(inv.customerName)}</b>
        ${inv.customerMobile ? `<div>Mobile: ${E(inv.customerMobile)}</div>` : ''}
        ${inv.customerGstin ? `<div>GSTIN: ${E(inv.customerGstin)}</div>` : ''}
        ${inv.customerAddress ? `<div class="mu">${E(inv.customerAddress)}</div>` : ''}
      </div>
      <div class="inv-box">
        <h4>Invoice summary</h4>
        <div>Items: <b>${inv.items.length}</b></div>
        <div>Net Payable: <b>${Mdec(inv.netPayable)}</b></div>
        <div>Received: <b>${Mdec(inv.amountReceived)}</b> · Balance: <b class="${duePos ? 'bad' : 'ok'}">${Mdec(inv.balanceDue)}</b></div>
      </div>
    </div>

    <table class="inv-tbl">
      <tr>
        <th>SKU / Item</th><th>Purity</th><th class="n">Gross</th><th class="n">Stone</th><th class="n">Net wt</th>
        <th class="n">Qty</th><th class="n">Rate/g</th><th class="n">Mkg + Wast</th><th class="n">Disc</th><th class="n">GST</th><th class="n">Amount</th>
      </tr>
      ${inv.items.map(it => {
        const q = B(it.quantity);
        const mkgWast = (P(it.makingAmount, 2) + P(it.wastageAmount, 2)) * q;
        const gstLine = P(it.gstAmount, 2);
        return `<tr>
          <td><b>${E(it.sku)}</b> ${E(it.productName)}</td>
          <td>${E(it.purityCode)}</td>
          <td class="n">${it.grossWeight} g</td>
          <td class="n">${it.stoneWeight} g</td>
          <td class="n">${it.netWeight} g</td>
          <td class="n">${it.quantity}</td>
          <td class="n">${Mdec(it.goldRate)}</td>
          <td class="n">${M(mkgWast)}</td>
          <td class="n">${Mdec(it.discountAmount)}</td>
          <td class="n">${M(gstLine)}</td>
          <td class="n"><b>${Mdec(it.lineTotal)}</b></td>
        </tr>`;
      }).join('')}
    </table>

    <div class="inv-grid">
      <div>
        ${inv.oldGoldExchange ? `
          <div class="inv-box" style="margin-bottom:10px">
            <h4>Old gold exchange</h4>
            <div>Gross: ${inv.oldGoldExchange.grossWeight} g · Deduction: ${inv.oldGoldExchange.stoneWeight} g · Net: ${inv.oldGoldExchange.netGoldWeight} g</div>
            <div>Touch: ${inv.oldGoldExchange.purityTouch} · Fine: ${inv.oldGoldExchange.fineWeight} g @ ${Mdec(inv.oldGoldExchange.applicableGoldRate)}/g</div>
            <div>Refining: ${inv.oldGoldExchange.deductionPercent}% (−${Mdec(inv.oldGoldExchange.deductionAmount)}) · Credit: <b>${Mdec(inv.oldGoldExchange.finalExchangeAmount)}</b></div>
            <div class="mu">Testing: ${E(inv.oldGoldExchange.testingResult || 'Verified')}</div>
          </div>` : ''}
        <div class="inv-box">
          <h4>Payment transactions</h4>
          ${inv.payments && inv.payments.length
            ? inv.payments.map(p => `<div class="lg"><span>${E(p.paymentMethod)}${p.referenceNumber ? ' · Ref: ' + E(p.referenceNumber) : ''}</span><b>${Mdec(p.amount)}</b></div>`).join('')
            : '<div class="mu">No payments recorded yet.</div>'}
          ${duePos ? `
            <div class="ln np"></div>
            <div class="f np" style="margin:6px 0">
              <input id="inv_pay_amt" type="number" step="0.01" min="0.01" max="${E(inv.balanceDue)}" value="${E(inv.balanceDue)}">
              <select id="inv_pay_mode"><option value="CASH">Cash</option><option value="UPI">UPI</option><option value="CARD">Card</option><option value="BANK_TRANSFER">Bank transfer</option></select>
              <input id="inv_pay_ref" placeholder="Ref / Txn ID">
            </div>
            <button class="g np" type="button" ${state.invoiceBusy ? 'disabled' : ''} onclick="collectInvoicePayment(${inv.id})">Record payment</button>
          ` : ''}
        </div>
        <div class="sub-note" style="margin-top:8px"><b>Amount in words:</b> ${E(inv.amountInWords)}</div>
      </div>

      <div class="inv-sum">
        <div class="lg"><span>Subtotal</span><span>${Mdec(inv.subtotal)}</span></div>
        ${P(inv.discountAmount, 2) > 0n ? `<div class="lg"><span>Discount (${inv.discountPercent}%)</span><span>−${Mdec(inv.discountAmount)}</span></div>` : ''}
        <div class="lg"><span>Taxable amount</span><span>${Mdec(inv.taxableAmount)}</span></div>
        ${P(inv.igstAmount, 2) > 0n
          ? `<div class="lg"><span>IGST</span><span>${Mdec(inv.igstAmount)}</span></div>`
          : `<div class="lg"><span>CGST</span><span>${Mdec(inv.cgstAmount)}</span></div><div class="lg"><span>SGST</span><span>${Mdec(inv.sgstAmount)}</span></div>`}
        ${P(inv.additionalCharges, 2) > 0n ? `<div class="lg"><span>Additional charges</span><span>${Mdec(inv.additionalCharges)}</span></div>` : ''}
        ${P(inv.roundOff, 2) !== 0n ? `<div class="lg"><span class="mu">Round off</span><span class="mu">${Mdec(inv.roundOff)}</span></div>` : ''}
        <div class="lg"><span>Invoice total</span><b>${Mdec(inv.invoiceTotal)}</b></div>
        ${P(inv.oldGoldAmount, 2) > 0n ? `<div class="lg"><span>Old gold exchange</span><span>−${Mdec(inv.oldGoldAmount)}</span></div>` : ''}
        <div class="ln"></div>
        <div class="lg"><b>Net payable</b><b class="tot" style="margin:0">${Mdec(inv.netPayable)}</b></div>
        <div class="lg"><span>Amount received</span><span>${Mdec(inv.amountReceived)}</span></div>
        <div class="lg"><span>Balance due</span><b class="${duePos ? 'bad' : 'ok'}">${Mdec(inv.balanceDue)}</b></div>
      </div>
    </div>

    <div class="inv-foot">
      <div>
        <b>Terms &amp; Conditions</b>
        <div class="mu" style="white-space:pre-line">${E(inv.termsAndConditions || 'Subject to local jurisdiction.')}</div>
      </div>
      <div class="inv-sign">
        <div>For ${E(inv.businessName)}</div>
        <div class="sig-line">Authorized Signatory</div>
      </div>
    </div>

    <div class="btn-row np">
      <button class="b" type="button" onclick="window.print()">Print invoice</button>
      <button class="g" type="button" ${state.invoiceBusy ? 'disabled' : ''} onclick="downloadInvoicePdf(state.invoice)">${state.invoiceBusy ? 'Preparing PDF…' : 'Download PDF'}</button>
      <button class="g" type="button" onclick="closeInvoice()">Close</button>
    </div>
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

function render() {
  $('#sb').innerHTML = `<h1>${ico('prods', 22)}<span>${E(state.shopName)}</span></h1><button class="new" onclick="location.href='new-sale.html'">${ico('plus')}New sale</button>` +
    NAV.map(([k, l]) => k === '-' ? `<div class="gh">${l}</div>` : `<button class="${pg === k ? 'on' : ''}" onclick="location.href='${NAV_LINKS[k] || 'dashboard.html'}'">${ico(k)}${l}</button>`).join('') +
    '<div class="hint">Press N for a new sale</div>';
  $('#app').innerHTML = renderSale();
  if (state.modal === 'new-customer') $('#o').innerHTML = renderNewCustomerModal();
  else if (state.modal === 'lookup-invoice') $('#o').innerHTML = renderLookupModal();
  else if (state.invoice) $('#o').innerHTML = renderInvoiceModal();
  else $('#o').innerHTML = '';
}

addEventListener('keydown', e => {
  if (e.key === 'n' && !e.metaKey && !e.ctrlKey && !/INPUT|SELECT|TEXTAREA/.test(document.activeElement.tagName)) {
    $('#ai')?.focus();
  }
});

render();
loadInitialData();
