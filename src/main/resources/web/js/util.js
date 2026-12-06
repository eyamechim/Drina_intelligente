// Utilitaires : gabarits HTML surs (echappement automatique), formats francais, especes.

class Raw { constructor(s) { this.s = s; } toString() { return this.s; } }

export const esc = (s) => String(s ?? '').replace(/[&<>"']/g,
  (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

const rendre = (v) => (v instanceof Raw ? v.s : Array.isArray(v) ? v.map(rendre).join('')
  : v === null || v === undefined || v === false ? '' : esc(v));

/** Gabarit : toute valeur interpolee est echappee (anti-XSS), sauf celles venant de html() ou raw(). */
export function html(strings, ...vals) {
  let out = '';
  strings.forEach((s, i) => { out += s; if (i < vals.length) out += rendre(vals[i]); });
  return new Raw(out);
}
export const raw = (s) => new Raw(s);

export const $ = (sel, root = document) => root.querySelector(sel);
export const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];
export const mount = (el, tpl) => { el.innerHTML = tpl.toString(); };

// ---------------------------------------------------------------- formats

const nf = new Intl.NumberFormat('fr-FR');
const nf2 = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 2 });
export const nombre = (n) => nf.format(n ?? 0);

/** 587 -> "587 g" ; 2730 -> "2,73 kg" ; 1 250 000 -> "1 250 kg" */
export function poids(g) {
  g = g ?? 0;
  if (g < 1000) return `${nombre(g)} g`;
  const kg = g / 1000;
  return `${kg >= 100 ? nf.format(Math.round(kg)) : nf2.format(kg)} kg`;
}

export function ilya(ts, now = Date.now()) {
  if (!ts) return '—';
  const s = Math.max(0, Math.round((now - ts) / 1000));
  if (s < 5) return "à l'instant";
  if (s < 60) return `il y a ${s} s`;
  const m = Math.round(s / 60);
  if (m < 60) return `il y a ${m} min`;
  const h = Math.round(m / 60);
  if (h < 24) return `il y a ${h} h`;
  const j = Math.round(h / 24);
  return `il y a ${j} j`;
}

export const heure = (ts) => new Date(ts).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
export const dateCourte = (ts) => new Date(ts).toLocaleDateString('fr-FR', { day: 'numeric', month: 'long', year: 'numeric' });
export const jourCourt = (ts) => new Date(ts).toLocaleDateString('fr-FR', { weekday: 'short', day: 'numeric' }).replace('.', '');
export const heureCourte = (ts) => `${String(new Date(ts).getHours()).padStart(2, '0')}h`;
export const coord = (n) => Number(n).toFixed(5);

// ---------------------------------------------------------------- especes

export const ESPECES = {
  DORADE: { couleur: '#e0526a' },
  LOUP:   { couleur: '#f3ebf9' },
  PAGEOT: { couleur: '#cda6be' },
  MULET:  { couleur: '#8f5fa8' },
  ROUGET: { couleur: '#ff8a65' },
  SEICHE: { couleur: '#6fb7c4' },
  MEROU:  { couleur: '#e8b04a' },
};
export const couleurEspece = (code) => (ESPECES[code] || { couleur: '#cda6be' }).couleur;

/** Petit poisson stylise teinte a la couleur de l'espece. */
export function poisson(couleur, taille = 22) {
  return raw(`<svg class="fish" width="${taille}" height="${Math.round(taille * 0.6)}" viewBox="0 0 40 24" aria-hidden="true">` +
    `<path d="M2 12C8 3 20 1 29 8l9-6v20l-9-6C20 23 8 21 2 12Z" fill="${esc(couleur)}"/>` +
    `<circle cx="9" cy="10" r="1.7" fill="#1a0a18"/></svg>`);
}

export const ETATS = {
  en_ligne: { label: 'En ligne', classe: 'ok' },
  en_veille: { label: 'En veille', classe: 'warn' },
  hors_ligne: { label: 'Hors ligne', classe: 'off' },
};

export const COULEURS_DRINA = ['#9d0221', '#e0526a', '#e8b04a', '#f3ebf9', '#cda6be', '#6fb7c4', '#8f5fa8'];
export const MATERIAUX = [
  { code: 'Palmes', label: 'Palmes' }, { code: 'Bois', label: 'Bois' },
  { code: 'Metal', label: 'Métal' }, { code: 'Filet', label: 'Filet' },
];
export const matLabel = (code) => (MATERIAUX.find((m) => m.code === code) || { label: code }).label;

// ---------------------------------------------------------------- stockage local (facultatif)

export const stockage = {
  lire(cle, defaut) { try { const v = localStorage.getItem(cle); return v === null ? defaut : JSON.parse(v); } catch { return defaut; } },
  ecrire(cle, val) { try { localStorage.setItem(cle, JSON.stringify(val)); } catch { /* prive / bloque */ } },
};

/** Anime un nombre de 0 jusqu'a sa valeur (respecte prefers-reduced-motion). */
export function compter(el, valeur, formater = nombre, duree = 900) {
  if (matchMedia('(prefers-reduced-motion: reduce)').matches || valeur === 0) { el.textContent = formater(valeur); return; }
  const t0 = performance.now();
  const pas = (t) => {
    const p = Math.min(1, (t - t0) / duree);
    el.textContent = formater(Math.round(valeur * (1 - Math.pow(1 - p, 3))));
    if (p < 1 && el.isConnected) requestAnimationFrame(pas);
  };
  requestAnimationFrame(pas);
}
