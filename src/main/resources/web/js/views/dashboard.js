// Tableau de bord : chiffres cles, activite, flux en direct, repartition par espece, carte, mes drinas.
import { api } from '../api.js';
import { state, on, reglerSon } from '../state.js';
import { mandala } from '../mandala.js';
import { html, raw, mount, nombre, poids, couleurEspece, heureCourte, jourCourt, $, $$, ilya } from '../util.js';
import { histogramme, repartition } from '../charts.js';
import { carteDrinas } from '../map.js';
import { creerFlux } from '../components/feed.js';
import { drinaCard } from '../components/drinaCard.js';

const kpi = (ico, libelle, valeur, sous) => html`<div class="kpi"><span class="kpi-ico" aria-hidden="true">${ico}</span><div><span class="kpi-lib">${libelle}</span><strong class="kpi-val">${valeur}</strong><small>${sous}</small></div></div>`;

export default async function dashboard({ root }) {
  let data = await api.get('/api/dashboard');
  let periode = 'heures';
  let carte = null, signatureCarte = '';
  const nettoyages = [];

  mount(root, html`
  <section class="page">
    <header class="page-tete">
      <div><p class="eyebrow">Tableau de bord</p><h1>Bonjour, ${state.user.nom}</h1>
        <p class="lead">Voici l'état de vos drinas en ce moment.</p></div>
      <a class="btn btn-primary" href="#/drinas?nouvelle=1">+ Nouvelle drina</a>
    </header>
    <div id="pretes"></div>
    <div id="vide"></div>
    <div id="contenu">
      <div class="kpis" id="kpis"></div>
      <div class="grille-2">
        <article class="card"><header class="card-tete"><h2>Activité</h2>
          <div class="segmented segmented-sm" role="radiogroup" aria-label="Période">
            <label><input type="radio" name="periode" value="heures" checked><span>24 heures</span></label>
            <label><input type="radio" name="periode" value="jours"><span>7 jours</span></label></div></header>
          <div id="graphique"></div></article>
        <article class="card feed-card"><header class="card-tete"><h2>En direct <span class="live" id="live"><i></i><b>connecté</b></span></h2>
          <div class="outils"><select id="filtre" aria-label="Filtrer les notifications"><option value="toutes">Toutes</option><option value="rares">Espèces rares</option><option value="lourds">Plus de 1 kg</option></select>
            <button type="button" class="btn-icon son" id="son" aria-pressed="${state.son}" title="Alerte sonore des espèces rares">${state.son ? '🔔' : '🔕'}</button></div></header>
          <ol class="feed" id="feed" aria-live="off"></ol></article>
      </div>
      <div class="grille-2">
        <article class="card"><header class="card-tete"><h2>Répartition par espèce</h2></header><ul class="reps" id="especes"></ul></article>
        <article class="card"><header class="card-tete"><h2>Carte de mes drinas</h2></header><div class="map" id="carte"></div></article>
      </div>
      <section><div class="section-ligne"><h2>Mes drinas</h2><a href="#/drinas">Tout gérer →</a></div><div class="cartes" id="drinas"></div></section>
    </div>
  </section>`);

  const flux = creerFlux($('#feed', root));
  flux.init(data.recentes);

  function rendre() {
    const t = data.totaux;
    const vide = t.drinas === 0;
    $('#contenu', root).hidden = vide;
    $('#vide', root).innerHTML = vide ? html`<div class="vide-carte"><div aria-hidden="true">${raw(mandala(160, { className: 'tourne lent' }))}</div>
      <h2>Créez votre première drina</h2><p>Donnez-lui un nom, placez-la sur la carte, et regardez arriver les premiers poissons.</p>
      <a class="btn btn-primary btn-lg" href="#/drinas?nouvelle=1">+ Nouvelle drina</a></div>`.toString() : '';
    const dangers = data.drinas.flatMap((d) => [
      d.de3ech ? html`<a class="bandeau-danger" href="#/drinas/${d.id}"><span aria-hidden="true">🦈</span><div><strong>Ya wkhaya, rod belek ala hwayetek !</strong><small>Un De3ech est dans « ${d.nom} » : ${d.de3ech.poissonsEnDanger} poisson(s) en danger. Viens vite le retirer !</small></div><i aria-hidden="true">→</i></a>`.toString() : '',
      d.position && d.position.deplacee ? html`<a class="bandeau-danger" href="#/drinas/${d.id}"><span aria-hidden="true">🚨</span><div><strong>Msiba ! « ${d.nom} » a bougé</strong><small>La drina est à ${d.position.ecartMetres} m de sa place : déplacement ou vol probable.</small></div><i aria-hidden="true">→</i></a>`.toString() : '',
    ]).join('');
    const pretes = data.drinas.filter((d) => d.prete);
    $('#pretes', root).innerHTML = dangers + pretes.map((d) => html`<a class="bandeau-prete" href="#/drinas/${d.id}" style="--c:${d.couleur}">
      <span aria-hidden="true">🎣</span><div><strong>Ya wkhaya, ija hez drintek !</strong><small>« ${d.nom} » est pleine (${d.remplissage}/${d.seuil} poissons) — prête à être récupérée.</small></div><i aria-hidden="true">→</i></a>`.toString()).join('');
    if (vide) return;

    $('#kpis', root).innerHTML = [
      kpi('🧺', 'Drinas en ligne', `${t.enLigne}/${t.drinas}`, 'sondes actives'),
      kpi('🐟', 'Poissons détectés', nombre(t.captures), `+${nombre(t.dernieres24h)} sur 24 h`),
      kpi('⚖️', 'Poids total', poids(t.poidsGrammes), `moyenne ${poids(t.poidsMoyenGrammes)}`),
      kpi('⭐', 'Espèces rares', nombre(t.rares), 'alertes déclenchées'),
      kpi('⏱️', 'Dernière heure', nombre(t.derniereHeure), 'poissons'),
    ].map(String).join('');

    const serie = periode === 'heures'
      ? data.heures.map((h) => ({ etiquette: heureCourte(h.t), valeur: h.nombre, detail: poids(h.poidsGrammes) }))
      : data.jours.map((j) => ({ etiquette: jourCourt(j.t), valeur: j.nombre, detail: poids(j.poidsGrammes) }));
    $('#graphique', root).innerHTML = histogramme(serie, { aria: periode === 'heures' ? 'Poissons par heure sur 24 heures' : 'Poissons par jour sur 7 jours' });
    $('#especes', root).innerHTML = data.especes.length ? repartition(data.especes, couleurEspece) : '<li class="muted">Pas encore de données.</li>';
    $('#drinas', root).innerHTML = data.drinas.map((d) => drinaCard(d).toString()).join('');

    const sig = data.drinas.map((d) => `${d.id}:${d.latitude}:${d.longitude}:${d.couleur}`).join('|');
    if (sig !== signatureCarte) {
      signatureCarte = sig;
      if (carte) carte.destroy();
      const el = $('#carte', root); el.innerHTML = '';
      carteDrinas(el, data.drinas).then((c) => { carte = c; });
    }
  }
  rendre();

  async function rafraichir() { try { data = await api.get('/api/dashboard'); rendre(); } catch { /* reessai au prochain cycle */ } }
  let attente = null;
  const planifier = () => { clearTimeout(attente); attente = setTimeout(rafraichir, 2000); };

  root.addEventListener('change', (e) => {
    if (e.target.name === 'periode') { periode = e.target.value; rendre(); }
    if (e.target.id === 'filtre') flux.filtrer(e.target.value);
  });
  $('#son', root).addEventListener('click', () => reglerSon(!state.son));
  const etatLive = (actif) => { const l = $('#live', root); if (!l) return; l.classList.toggle('off', !actif); $('b', l).textContent = actif ? 'connecté' : 'reconnexion…'; };
  etatLive(state.direct);

  nettoyages.push(on('alerte', () => planifier()));
  nettoyages.push(on('capture', (c) => { flux.ajouter(c); planifier(); }));
  nettoyages.push(on('direct', etatLive));
  nettoyages.push(on('son', (a) => { const b = $('#son', root); if (b) { b.textContent = a ? '🔔' : '🔕'; b.setAttribute('aria-pressed', a); } }));
  const t1 = setInterval(rafraichir, 30000);
  const t2 = setInterval(() => { flux.majTemps(); $$('.drina-card time[data-ts]', root).forEach((t) => { t.textContent = ilya(+t.dataset.ts); }); }, 10000);

  return () => { clearTimeout(attente); clearInterval(t1); clearInterval(t2); nettoyages.forEach((f) => f()); if (carte) carte.destroy(); };
}
