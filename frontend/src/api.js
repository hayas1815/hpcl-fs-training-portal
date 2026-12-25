// Small fetch wrapper around the Spring Boot REST API.
// The JWT is kept in localStorage and attached as a Bearer token on every authenticated call.

const TOKEN_KEY = 'fs_token';
const USER_KEY = 'fs_user';

export class ApiError extends Error {
  constructor(message, status) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

export function getToken() {
  return localStorage.getItem(TOKEN_KEY);
}

export function setSession(token, user) {
  localStorage.setItem(TOKEN_KEY, token);
  localStorage.setItem(USER_KEY, JSON.stringify(user));
}

export function clearSession() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
}

export function getStoredUser() {
  try {
    const raw = localStorage.getItem(USER_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

async function extractError(res) {
  try {
    const data = await res.json();
    if (data && data.message) return data.message;
    if (data && data.errors) return Object.values(data.errors).join(' ');
  } catch {
    // response was not JSON
  }
  return `Request failed (${res.status})`;
}

export async function api(path, { method = 'GET', body, auth = true } = {}) {
  const headers = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const token = getToken();
  if (auth && token) headers.Authorization = `Bearer ${token}`;

  let res;
  try {
    res = await fetch(`/api${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError('Cannot reach the server. Please check that the backend is running.', 0);
  }

  if (res.status === 401 && auth) {
    window.dispatchEvent(new CustomEvent('fs-unauthorized'));
  }
  if (!res.ok) {
    throw new ApiError(await extractError(res), res.status);
  }
  if (res.status === 204) return null;
  const text = await res.text();
  return text ? JSON.parse(text) : null;
}

export async function uploadFile(path, file) {
  const form = new FormData();
  form.append('file', file);
  const headers = { Accept: 'application/json' };
  const token = getToken();
  if (token) headers.Authorization = `Bearer ${token}`;
  let res;
  try {
    res = await fetch(`/api${path}`, { method: 'POST', headers, body: form });
  } catch {
    throw new ApiError('Cannot reach the server. Please check that the backend is running.', 0);
  }
  if (res.status === 401) window.dispatchEvent(new CustomEvent('fs-unauthorized'));
  if (!res.ok) throw new ApiError(await extractError(res), res.status);
  return res.json();
}

export async function downloadFile(path) {
  const headers = {};
  const token = getToken();
  if (token) headers.Authorization = `Bearer ${token}`;
  let res;
  try {
    res = await fetch(`/api${path}`, { headers });
  } catch {
    throw new ApiError('Cannot reach the server. Please check that the backend is running.', 0);
  }
  if (res.status === 401) window.dispatchEvent(new CustomEvent('fs-unauthorized'));
  if (!res.ok) throw new ApiError(await extractError(res), res.status);
  const blob = await res.blob();
  let filename = 'download';
  const cd = res.headers.get('Content-Disposition');
  const match = cd && cd.match(/filename="?([^";]+)"?/i);
  if (match) filename = match[1];
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 2000);
  return filename;
}

export function buildQuery(params) {
  const q = new URLSearchParams();
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') q.set(key, value);
  });
  const s = q.toString();
  return s ? `?${s}` : '';
}
