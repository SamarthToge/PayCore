const AUTH_BASE_URL =
  import.meta.env.VITE_AUTH_API_BASE_URL || 'http://localhost:8081/api/v1/auth';
const CORE_BASE_URL =
  import.meta.env.VITE_CORE_API_BASE_URL || 'http://localhost:8080/api/v1';

const TOKEN_STORAGE_KEY = 'paycore_access_token';
const USER_STORAGE_KEY = 'paycore_current_user';

export class ApiError extends Error {
  constructor(message, { status, title, errors, type } = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.title = title;
    this.errors = errors || null;
    this.type = type || null;
  }
}

export function getStoredAccessToken() {
  return sessionStorage.getItem(TOKEN_STORAGE_KEY) || localStorage.getItem(TOKEN_STORAGE_KEY);
}

export function getStoredUser() {
  const raw = sessionStorage.getItem(USER_STORAGE_KEY) || localStorage.getItem(USER_STORAGE_KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

export function persistSession(accessToken, user) {
  if (accessToken) {
    sessionStorage.setItem(TOKEN_STORAGE_KEY, accessToken);
    localStorage.setItem(TOKEN_STORAGE_KEY, accessToken);
  }
  if (user) {
    const serialized = JSON.stringify(user);
    sessionStorage.setItem(USER_STORAGE_KEY, serialized);
    localStorage.setItem(USER_STORAGE_KEY, serialized);
  }
}

export function clearSession() {
  sessionStorage.removeItem(TOKEN_STORAGE_KEY);
  sessionStorage.removeItem(USER_STORAGE_KEY);
  localStorage.removeItem(TOKEN_STORAGE_KEY);
  localStorage.removeItem(USER_STORAGE_KEY);
}

export function createIdempotencyKey(prefix = 'paycore') {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return `${prefix}-${crypto.randomUUID()}`;
  }
  return `${prefix}-${Date.now()}-${Math.random().toString(16).slice(2, 10)}`;
}

async function parseErrorResponse(response) {
  let message = `Request failed (${response.status})`;
  let title = response.statusText || 'Error';
  let errors = null;
  let type = null;

  try {
    const contentType = response.headers.get('content-type') || '';
    if (contentType.includes('json')) {
      const data = await response.json();
      title = data.title || data.error || title;
      message = data.detail || data.message || data.error || message;
      errors = data.errors || null;
      type = data.type || null;
      if (errors && typeof errors === 'object') {
        const firstFieldMsg = Object.entries(errors)
          .map(([field, msg]) => `${field}: ${msg}`)
          .join('; ');
        if (firstFieldMsg) {
          message = `${message} (${firstFieldMsg})`;
        }
      }
    } else {
      const text = await response.text();
      if (text) message = text;
    }
  } catch {
    // Keep fallback status message when response body cannot be parsed.
  }

  return new ApiError(message, {
    status: response.status,
    title,
    errors,
    type,
  });
}

let refreshInFlight = null;

async function refreshAccessToken() {
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      const response = await fetch(`${AUTH_BASE_URL}/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
      });
      if (!response.ok) {
        clearSession();
        throw await parseErrorResponse(response);
      }
      const data = await response.json();
      persistSession(data.accessToken, data.user);
      return data.accessToken;
    })().finally(() => {
      refreshInFlight = null;
    });
  }
  return refreshInFlight;
}

async function coreRequest(path, { method = 'GET', body, headers = {}, retryOnAuth = true } = {}) {
  const token = getStoredAccessToken();
  const requestHeaders = {
    ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...headers,
  };

  const response = await fetch(`${CORE_BASE_URL}${path}`, {
    method,
    headers: requestHeaders,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  if (response.status === 401 && retryOnAuth) {
    try {
      const newToken = await refreshAccessToken();
      return await coreRequest(path, {
        method,
        body,
        headers: {
          ...headers,
          Authorization: `Bearer ${newToken}`,
        },
        retryOnAuth: false,
      });
    } catch {
      clearSession();
      throw new ApiError('Your session expired. Please sign in again.', {
        status: 401,
        title: 'Session Expired',
      });
    }
  }

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  if (response.status === 204) {
    return null;
  }

  const contentType = response.headers.get('content-type') || '';
  if (contentType.includes('json')) {
    return response.json();
  }
  return response.text();
}

export const authApi = {
  async login(email, password) {
    const response = await fetch(`${AUTH_BASE_URL}/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      credentials: 'include',
      body: JSON.stringify({ email, password }),
    });
    if (!response.ok) {
      throw await parseErrorResponse(response);
    }
    const data = await response.json();
    persistSession(data.accessToken, data.user);
    return data;
  },

  async signup({ name, email, password, role = 'USER' }) {
    const response = await fetch(`${AUTH_BASE_URL}/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        name: name?.trim() || email.split('@')[0],
        email: email.trim(),
        password,
        roles: [{ name: role === 'ADMIN' ? 'ROLE_ADMIN' : 'ROLE_USER' }],
      }),
    });
    if (!response.ok) {
      throw await parseErrorResponse(response);
    }
    return response.json();
  },

  async logout() {
    try {
      await fetch(`${AUTH_BASE_URL}/logout`, {
        method: 'POST',
        credentials: 'include',
      });
    } catch {
      // Clear local session regardless of network reachability.
    } finally {
      clearSession();
    }
  },
};

export const financeApi = {
  getDashboardSummary(month) {
    const query = month ? `?month=${encodeURIComponent(month)}` : '';
    return coreRequest(`/dashboard/summary${query}`);
  },

  listAccounts() {
    return coreRequest('/accounts');
  },

  createAccount(payload) {
    return coreRequest('/accounts', { method: 'POST', body: payload });
  },

  listTransactions({ category, type } = {}) {
    const params = new URLSearchParams();
    if (category) params.set('category', category);
    if (type) params.set('type', type);
    const suffix = params.toString() ? `?${params.toString()}` : '';
    return coreRequest(`/transactions${suffix}`);
  },

  createTransaction(payload) {
    return coreRequest('/transactions', { method: 'POST', body: payload });
  },

  updateTransaction(id, payload) {
    return coreRequest(`/transactions/${id}`, { method: 'PUT', body: payload });
  },

  deleteTransaction(id) {
    return coreRequest(`/transactions/${id}`, { method: 'DELETE' });
  },

  listGoals(status) {
    const query = status ? `?status=${encodeURIComponent(status)}` : '';
    return coreRequest(`/goals${query}`);
  },

  createGoal(payload) {
    return coreRequest('/goals', { method: 'POST', body: payload });
  },

  updateGoal(id, payload) {
    return coreRequest(`/goals/${id}`, { method: 'PATCH', body: payload });
  },

  deleteGoal(id) {
    return coreRequest(`/goals/${id}`, { method: 'DELETE' });
  },

  listLoans(name) {
    const query = name ? `?name=${encodeURIComponent(name)}` : '';
    return coreRequest(`/loans${query}`);
  },

  createLoan(payload) {
    return coreRequest('/loans', { method: 'POST', body: payload });
  },

  updateLoan(id, payload) {
    return coreRequest(`/loans/${id}`, { method: 'PATCH', body: payload });
  },

  deleteLoan(id) {
    return coreRequest(`/loans/${id}`, { method: 'DELETE' });
  },

  createWallet() {
    return coreRequest('/wallets', { method: 'POST' });
  },

  getMyWallet() {
    return coreRequest('/wallets/me');
  },

  getMyWalletLedger() {
    return coreRequest('/wallets/me/ledger');
  },

  createTopUpOrder(payload) {
    return coreRequest('/wallets/me/topups/order', { method: 'POST', body: payload });
  },

  verifyTopUp(payload, idempotencyKey) {
    return coreRequest('/wallets/me/topups/verify', {
      method: 'POST',
      body: payload,
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
    });
  },

  transferWallet(payload, idempotencyKey) {
    return coreRequest('/wallets/transfers', {
      method: 'POST',
      body: payload,
      headers: { 'Idempotency-Key': idempotencyKey },
    });
  },

  reconcileWallets() {
    return coreRequest('/wallets/reconcile');
  },
};
