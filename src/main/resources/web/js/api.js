// Client de l'API REST du serveur Java. Toutes les donnees du site passent par ici.

export class ApiError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}

async function appel(methode, url, corps) {
  const options = { method: methode, headers: { 'X-Drina-Client': 'web' }, credentials: 'same-origin' };
  if (corps !== undefined) {
    options.headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(corps);
  }
  let res;
  try {
    res = await fetch(url, options);
  } catch {
    throw new ApiError(0, "Serveur injoignable. Vérifiez que le serveur Drina (ServerMain) est démarré.");
  }
  let data = null;
  if ((res.headers.get('content-type') || '').includes('json')) data = await res.json().catch(() => null);
  if (!res.ok) {
    if (res.status === 401 && !url.startsWith('/api/auth/login')) window.dispatchEvent(new CustomEvent('drina:non-connecte'));
    throw new ApiError(res.status, (data && data.erreur) || `Erreur ${res.status}`);
  }
  return data;
}

export const api = {
  get: (u) => appel('GET', u),
  post: (u, b = {}) => appel('POST', u, b),
  put: (u, b = {}) => appel('PUT', u, b),
  del: (u) => appel('DELETE', u),
};
