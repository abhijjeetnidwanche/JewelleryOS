/* Shared API client for JewelleryOS backend-connected pages.
   In local development, pages communicate with the JewelleryOS backend without a login popup.
   Token helpers are retained for future authentication re-enablement. */
(() => {
  const AUTH_KEY = 'jewelleryos.jwt.v1';

  const API_BASE = (() => {
    if (window.JEWELLERYOS_API_BASE) return String(window.JEWELLERYOS_API_BASE).replace(/\/$/, '');
    if (location.protocol === 'file:') return 'http://localhost:8085';
    if (['5500', '5501', '3000', '5173'].includes(location.port)) {
      return `${location.protocol}//${location.hostname || 'localhost'}:8085`;
    }
    return '';
  })();

  function getToken() {
    try {
      return sessionStorage.getItem(AUTH_KEY) || localStorage.getItem(AUTH_KEY) || '';
    } catch (_) {
      return '';
    }
  }

  function setToken(token) {
    const val = String(token || '').trim();
    try {
      if (val) {
        sessionStorage.setItem(AUTH_KEY, val);
        localStorage.setItem(AUTH_KEY, val);
      } else {
        sessionStorage.removeItem(AUTH_KEY);
        localStorage.removeItem(AUTH_KEY);
      }
    } catch (_) {}
  }

  function clearToken() {
    setToken('');
  }

  async function executeFetch(path, options, timeoutMs, token) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    const headers = Object.assign({}, options.headers || {});
    if (!(options.body instanceof FormData) && !headers['Content-Type']) {
      headers['Content-Type'] = 'application/json';
    }
    if (token) {
      headers['Authorization'] = 'Bearer ' + token;
    }

    try {
      return await fetch(API_BASE + path, {
        ...options,
        headers,
        signal: controller.signal
      });
    } catch (err) {
      if (err.name === 'AbortError') {
        throw new Error('Request timed out. Check backend connection and try again.');
      }
      if (err instanceof TypeError && /fetch/i.test(err.message)) {
        const target = API_BASE || location.origin;
        throw new Error(`Cannot connect to JewelleryOS Spring Boot backend at ${target}.`);
      }
      throw err;
    } finally {
      clearTimeout(timer);
    }
  }

  async function apiFetch(path, options = {}, timeoutMs = 15000) {
    const token = options.skipAuth ? '' : getToken();
    let res = await executeFetch(path, options, timeoutMs, token);

    // If a stale JWT in browser storage was rejected, clear it and retry once without a token
    if (res.status === 401 && token && !options.skipAuth) {
      clearToken();
      res = await executeFetch(path, options, timeoutMs, '');
    }

    if (options.rawResponse) {
      if (!res.ok) {
        let msg = 'Request failed (' + res.status + ')';
        try {
          const errJson = await res.json();
          msg = errJson.message || msg;
        } catch (_) {}
        throw new Error(msg);
      }
      return res;
    }

    const text = await res.text();
    let data = null;
    if (text) {
      try { data = JSON.parse(text); } catch (_) { data = null; }
    }
    if (!res.ok) {
      throw new Error((data && data.message) || ('Request failed (' + res.status + ')'));
    }
    return data;
  }

  function sendUploadXhr(path, formData, token, onProgress) {
    return new Promise((resolve, reject) => {
      const xhr = new XMLHttpRequest();
      xhr.open('POST', API_BASE + path, true);
      if (token) {
        xhr.setRequestHeader('Authorization', 'Bearer ' + token);
      }
      xhr.upload.onprogress = ev => {
        if (ev.lengthComputable && typeof onProgress === 'function') {
          onProgress(Math.round((ev.loaded / ev.total) * 100));
        }
      };
      xhr.onload = () => {
        let data = null;
        if (xhr.responseText) {
          try { data = JSON.parse(xhr.responseText); } catch (_) {}
        }
        resolve({ status: xhr.status, data });
      };
      xhr.onerror = () => {
        const target = API_BASE || location.origin;
        reject(new Error(`Image upload failed. Cannot connect to ${target}.`));
      };
      xhr.send(formData);
    });
  }

  async function uploadWithProgress(path, formData, onProgress) {
    const token = getToken();
    let result = await sendUploadXhr(path, formData, token, onProgress);

    if (result.status === 401 && token) {
      clearToken();
      result = await sendUploadXhr(path, formData, '', onProgress);
    }

    if (result.status >= 200 && result.status < 300) {
      return result.data;
    }
    throw new Error((result.data && result.data.message) || ('Image upload failed (' + result.status + ')'));
  }

  window.JewelleryAuth = {
    AUTH_KEY,
    API_BASE,
    getToken,
    setToken,
    clearToken,
    apiFetch,
    uploadWithProgress
  };
})();
