// Page d'accueil publique : presentation + vrais chiffres de la plateforme (API /api/public/stats).
import { api } from '../api.js';
import { state } from '../state.js';
import { mandala } from '../mandala.js';
import { html, raw, mount, nombre, poids, poisson, couleurEspece, ilya, compter, $ } from '../util.js';

const FONCTIONS = [
  ['🐟', 'Détection en direct', "Chaque poisson qui entre dans une drina est signalé : espèce, poids, heure. Les espèces rares déclenchent une alerte."],
  ['📍', 'Position GPS', "Placez vos drinas sur la carte de Kerkennah et gardez un œil sur leur emplacement."],
  ['📊', 'Statistiques', "Prises par heure et par jour, répartition par espèce, poids total et moyen, record de pêche."],
  ['🧺', 'Vos drinas, à votre façon', "Créez, nommez, colorez et gérez autant de drinas que vous voulez ; chacune a sa propre page."],
  ['🔐', 'Compte personnel', "Inscription, connexion sécurisée : vous ne voyez et ne recevez que vos propres drinas."],
  ['⬇️', 'Export des données', "Téléchargez l'historique d'une drina au format CSV pour l'ouvrir dans Excel."],
];

const ETAPES = [
  ['Sonde', 'La drina détecte le poisson (espèce, poids).', 'Capteur simulé'],
  ['UDP', 'La sonde envoie un message court au serveur.', 'Socket UDP'],
  ['Serveur', 'Il vérifie la drina, enregistre la prise et la publie.', 'Java'],
  ['JMS', 'Un topic diffuse la capture à tous les abonnés.', 'ActiveMQ + JNDI'],
  ['Votre écran', 'Le site reçoit la capture en direct, sans recharger.', 'API REST + SSE'],
];

export default async function landing({ root }) {
  const connecte = !!state.user;
  mount(root, html`
  <section class="hero">
    <div class="hero-texte">
      <p class="eyebrow">Kerkennah · Sfax · Tunisie</p>
      <h1>La drina,<br><em>connectée.</em></h1>
      <p class="lead">Surveillez vos nasses de pêche traditionnelles en temps réel : chaque poisson détecté, son espèce et son poids, la position de vos drinas — depuis votre navigateur.</p>
      <div class="hero-actions">
        ${connecte
          ? html`<a class="btn btn-primary btn-lg" href="#/tableau-de-bord">Ouvrir mon tableau de bord →</a>`
          : html`<a class="btn btn-primary btn-lg" href="#/inscription">Créer mon compte</a><a class="btn btn-ghost btn-lg" href="#/connexion">Se connecter</a>`}
      </div>
    </div>
    <div class="hero-motif" aria-hidden="true">${raw(mandala(520, { className: 'tourne' }))}</div>
  </section>

  <section class="bande-stats" aria-label="La plateforme en chiffres">
    <div class="stat"><strong data-k="proprietaires">–</strong><span>pêcheurs inscrits</span></div>
    <div class="stat"><strong data-k="drinas">–</strong><span>drinas enregistrées</span></div>
    <div class="stat"><strong data-k="captures">–</strong><span>poissons détectés</span></div>
    <div class="stat"><strong data-k="poids">–</strong><span>de poisson pêché</span></div>
  </section>

  <section class="section">
    <div class="section-tete"><p class="eyebrow">En ce moment</p><h2>Dernières prises sur la plateforme</h2>
      <p class="muted">Des données réelles du serveur, anonymes, mises à jour en continu.</p></div>
    <ul class="ticker" id="ticker"><li class="muted">Chargement…</li></ul>
  </section>

  <section class="section" id="fonctionnalites">
    <div class="section-tete"><p class="eyebrow">Fonctionnalités</p><h2>Tout ce qu'il faut pour suivre vos drinas</h2></div>
    <div class="fonctions">${FONCTIONS.map(([i, t, d]) => html`<article class="fonction"><span class="fonction-ico" aria-hidden="true">${i}</span><h3>${t}</h3><p>${d}</p></article>`)}</div>
  </section>

  <section class="section">
    <div class="section-tete"><p class="eyebrow">Sous le capot</p><h2>Du poisson à votre écran, en quelques millisecondes</h2>
      <p class="muted">Une application répartie : chaque technologie a un rôle précis.</p></div>
    <ol class="etapes">${ETAPES.map(([t, d, tech], i) => html`<li><span class="etape-n">${i + 1}</span><h3>${t}</h3><p>${d}</p><small>${tech}</small></li>`)}</ol>
  </section>

  <section class="appel">
    <div class="appel-motif" aria-hidden="true"></div>
    <div class="appel-corps"><h2>Prêt à connecter votre première drina ?</h2>
      <p>Créez un compte gratuit, placez votre drina sur la carte et regardez les prises arriver.</p>
      <a class="btn btn-clair btn-lg" href="${connecte ? '#/drinas' : '#/inscription'}">${connecte ? 'Gérer mes drinas' : 'Commencer maintenant'}</a></div>
  </section>`);

  let premiere = true;
  async function charger() {
    try {
      const s = await api.get('/api/public/stats');
      const m = { proprietaires: [s.proprietaires, nombre], drinas: [s.drinas, nombre], captures: [s.captures, nombre], poids: [s.poidsGrammes, poids] };
      for (const [k, [val, fmt]] of Object.entries(m)) {
        const el = $(`[data-k="${k}"]`, root);
        if (!el) return;
        if (premiere) compter(el, val, fmt); else el.textContent = fmt(val);
      }
      premiere = false;
      const t = $('#ticker', root);
      if (t) t.innerHTML = s.recentes.length
        ? s.recentes.map((c) => html`<li class="${c.rare ? 'rare' : ''}">${poisson(couleurEspece(c.espece), 28)}<strong>${c.especeLabel}</strong><span>${poids(c.poidsGrammes)}</span><small>${ilya(c.timestamp)}</small></li>`.toString()).join('')
        : '<li class="muted">Aucune prise pour le moment — créez une drina et activez sa sonde simulée.</li>';
    } catch { /* serveur indisponible : les chiffres restent vides */ }
  }
  await charger();
  const timer = setInterval(charger, 6000);
  return () => clearInterval(timer);
}
