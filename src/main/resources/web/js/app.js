// Point d'entree : routeur (par "#"), en-tete, pied de page, alertes globales.
import { api } from './api.js';
import { state, on, emit } from './state.js';
import { demarrerDirect, arreterDirect, bip } from './live.js';
import { logo } from './mandala.js';
import { html, raw, mount, $, couleurEspece, poids } from './util.js';
import { toast } from './components/toast.js';

import landing from './views/landing.js';
import authView from './views/auth.js';
import dashboard from './views/dashboard.js';
import drinas from './views/drinas.js';
import drina from './views/drina.js';
import profil from './views/profil.js';
import alertesVue from './views/alertes.js';
import { demarrerAlertes } from './components/alertes.js';

const ROUTES = [
  { re: /^\/$/, vue: landing },
  { re: /^\/connexion$/, vue: authView('login'), invite: true },
  { re: /^\/inscription$/, vue: authView('register'), invite: true },
  { re: /^\/tableau-de-bord$/, vue: dashboard, auth: true },
  { re: /^\/drinas$/, vue: drinas, auth: true },
  { re: /^\/drinas\/(\d+)$/, vue: drina, auth: true },
  { re: /^\/alertes$/, vue: alertesVue, auth: true },
  { re: /^\/profil$/, vue: profil, auth: true },
];

const racine = $('#main');
let nettoyage = null;
let jeton = 0;

export const naviguer = (chemin) => { location.hash = '#' + chemin; };

function chemin() {
  const brut = location.hash.slice(1) || '/';
  const [path, qs] = brut.split('?');
  return { path: path.replace(/\/+$/, '') || '/', query: new URLSearchParams(qs || '') };
}

async function router() {
  const mon = ++jeton;
  if (nettoyage) { try { nettoyage(); } catch { /* ignore */ } nettoyage = null; }
  const { path, query } = chemin();
  const route = ROUTES.find((r) => r.re.test(path));
  document.body.classList.remove('nav-ouverte');
  window.scrollTo(0, 0);
  if (!route) { mount(racine, html`<section class="page"><div class="vide-carte"><h2>Page introuvable</h2><a class="btn btn-primary" href="#/">Retour à l'accueil</a></div></section>`); entete(); return; }
  if (route.auth && !state.user) { naviguer('/connexion?suite=' + encodeURIComponent(path)); return; }
  if (route.invite && state.user) { naviguer('/tableau-de-bord'); return; }

  entete();
  racine.innerHTML = '<div class="chargement" role="status"><span></span>Chargement…</div>';
  try {
    const params = path.match(route.re).slice(1);
    const sortie = await route.vue({ root: racine, params, query, naviguer });
    if (mon !== jeton) { if (typeof sortie === 'function') sortie(); return; }
    nettoyage = typeof sortie === 'function' ? sortie : null;
    racine.focus({ preventScroll: true });
  } catch (e) {
    if (mon !== jeton) return;
    if (e.status === 401) return; // gere par l'evenement non-connecte
    mount(racine, html`<section class="page"><div class="vide-carte"><h2>Oups, une erreur est survenue</h2><p>${e.message}</p><button class="btn btn-primary" onclick="location.reload()">Réessayer</button></div></section>`);
  }
}

// ---------------------------------------------------------------- en-tete et pied de page

function entete() {
  const { path } = chemin();
  const actif = (p) => (path === p || (p !== '/' && path.startsWith(p + '/')) ? ' aria-current="page"' : '');
  const u = state.user;
  mount($('#entete'), html`
    <div class="entete-in">
      <a class="marque" href="#/" aria-label="Drina Intelligente, accueil">${raw(logo(40))}<span><b>Drina</b><i>Intelligente</i></span></a>
      <button class="burger" type="button" aria-label="Menu" aria-expanded="false"><span></span><span></span><span></span></button>
      <nav class="nav" aria-label="Navigation principale">
        ${u ? html`
          <a href="#/tableau-de-bord"${raw(actif('/tableau-de-bord'))}>Tableau de bord</a>
          <a href="#/drinas"${raw(actif('/drinas'))}>Mes drinas</a>
          <a href="#/alertes"${raw(actif('/alertes'))}>Alertes${state.nonLues > 0 ? html` <span class="pastille" aria-label="${state.nonLues} non lues">${state.nonLues}</span>` : ''}</a>
          <a href="#/profil" class="nav-user"${raw(actif('/profil'))}><span class="avatar" aria-hidden="true">${(u.nom[0] || '?').toUpperCase()}</span>${u.nom}</a>
          <button type="button" class="btn btn-ghost btn-sm" id="deconnexion">Déconnexion</button>`
        : html`
          <a href="#/"${raw(actif('/'))}>Accueil</a>
          <a href="#/connexion"${raw(actif('/connexion'))}>Connexion</a>
          <a href="#/inscription" class="btn btn-primary btn-sm">Créer un compte</a>`}
      </nav>
    </div>
    <div class="bande-losange" aria-hidden="true"></div>`);
  const b = $('.burger');
  b.addEventListener('click', () => { const o = document.body.classList.toggle('nav-ouverte'); b.setAttribute('aria-expanded', o); });
  const d = $('#deconnexion');
  if (d) d.addEventListener('click', deconnexion);
}

async function deconnexion() {
  try { await api.post('/api/auth/logout'); } catch { /* deja deconnecte */ }
  etatDeconnecte();
  naviguer('/');
  toast('Vous êtes déconnecté.', { type: 'info' });
}

function etatDeconnecte() { state.user = null; arreterDirect(); entete(); }

function pied() {
  mount($('#pied'), html`<div class="bande-dents" aria-hidden="true"></div>
    <div class="pied-in"><div class="pied-marque">${raw(logo(34))}<div><b>Drina Intelligente</b><span>La nasse de pêche de Kerkennah, connectée.</span></div></div>
    <p>Mini-projet « Développement d'applications réparties » · LSI 3 · Faculté des Sciences de Sfax · 2026-2027<br>
    <small>Les capteurs des drinas sont simulés : l'objectif est l'architecture distribuée (UDP, JMS/JNDI, RMI, TCP, REST).</small></p></div>`);
}

// ---------------------------------------------------------------- demarrage

window.addEventListener('drina:non-connecte', () => {
  if (!state.user) return;
  etatDeconnecte();
  toast('Votre session a expiré. Reconnectez-vous.', { type: 'warn' });
  naviguer('/connexion');
});
on('utilisateur', () => entete());
on('non-lues', () => entete());
demarrerAlertes();

// alerte globale : espece rare detectee (toast dore + bip), quelle que soit la page
on('capture', (c) => {
  if (!c.rare) return;
  toast(`${c.especeLabel} · ${poids(c.poidsGrammes)} — ${c.drinaNom}`, { type: 'gold', titre: '⭐ Espèce rare !', duree: 7000 });
  bip();
});

(async function demarrer() {
  try { state.user = await api.get('/api/auth/me'); demarrerDirect(); } catch { state.user = null; }
  pied();
  window.addEventListener('hashchange', router);
  router();
})();
