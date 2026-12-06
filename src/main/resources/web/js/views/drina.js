// Page individuelle d'une drina : infos, etat, statistiques, poissons detectes (en direct), carte, actions.
import { api, ApiError } from '../api.js';
import { on } from '../state.js';
import { html, raw, mount, nombre, poids, couleurEspece, poisson, heure, heureCourte, jourCourt, dateCourte, coord, ilya, matLabel, $, $$, esc } from '../util.js';
import { histogramme, repartition } from '../charts.js';
import { carteDrinas } from '../map.js';
import { badgeEtat, jauge } from '../components/drinaCard.js';
import { formulaireDrina } from '../components/drinaForm.js';
import { confirmer } from '../components/modal.js';
import { toast } from '../components/toast.js';

const kpi = (ico, lib, val, sous) => html`<div class="kpi"><span class="kpi-ico" aria-hidden="true">${ico}</span><div><span class="kpi-lib">${lib}</span><strong class="kpi-val">${val}</strong><small>${sous}</small></div></div>`;

export default async function drinaPage({ root, params, naviguer }) {
  const id = +params[0];
  let d;
  try { d = await api.get(`/api/drinas/${id}`); }
  catch (e) {
    if (e instanceof ApiError && e.status === 404) {
      mount(root, html`<section class="page"><div class="vide-carte"><h2>Drina introuvable</h2><p>Cette drina n'existe pas ou ne fait pas partie de votre compte.</p><a class="btn btn-primary" href="#/drinas">← Mes drinas</a></div></section>`);
      return;
    }
    throw e;
  }
  let periode = 'heures', carte = null, lignes = d.recentes.slice();
  const nettoyages = [];

  mount(root, html`<section class="page">
    <nav class="fil" aria-label="Fil d'Ariane"><a href="#/drinas">Mes drinas</a><span aria-hidden="true">/</span><span id="fil-nom"></span></nav>
    <header class="drina-hero" id="hero"></header>
    <article class="card scenario" id="remplissage"></article>
    <div class="kpis kpis-6" id="kpis"></div>
    <div class="grille-2">
      <article class="card"><header class="card-tete"><h2>Activité de cette drina</h2>
        <div class="segmented segmented-sm" role="radiogroup" aria-label="Période">
          <label><input type="radio" name="periode" value="heures" checked><span>24 heures</span></label>
          <label><input type="radio" name="periode" value="jours"><span>7 jours</span></label></div></header>
        <div id="graphique"></div></article>
      <article class="card"><header class="card-tete"><h2>Espèces détectées</h2></header><ul class="reps" id="especes"></ul></article>
    </div>
    <div class="grille-2 grille-inverse">
      <article class="card"><header class="card-tete"><h2>Poissons détectés <span class="live" id="live"><i></i><b>en direct</b></span></h2>
        <button type="button" class="btn btn-ghost btn-sm" id="plus">Voir 200 derniers</button></header>
        <div class="table-wrap"><table class="table"><thead><tr><th>Heure</th><th>Espèce</th><th class="num">Poids</th><th>Statut</th></tr></thead><tbody id="lignes"></tbody></table></div></article>
      <div class="colonne">
        <article class="card"><header class="card-tete"><h2>Position</h2><a class="lien-osm" id="osm" target="_blank" rel="noopener">OpenStreetMap ↗</a></header>
          <div class="map map-petite" id="carte"></div><p class="coords" id="coords"></p></article>
        <article class="card"><header class="card-tete"><h2>Connexion de la sonde</h2></header><div id="sonde"></div></article>
      </div>
    </div>
  </section>`);

  const ligne = (c, nouveau) => html`<tr class="${c.rare ? 'rare' : ''}${nouveau ? ' nouveau' : ''}"><td><time data-ts="${c.timestamp}" title="${heure(c.timestamp)}">${heure(c.timestamp)}</time></td>
    <td><span class="esp">${poisson(couleurEspece(c.espece), 22)}${c.especeLabel}</span></td><td class="num">${poids(c.poidsGrammes)}</td>
    <td>${c.rare ? html`<span class="badge badge-gold">Espèce rare</span>` : html`<span class="muted">—</span>`}</td></tr>`;
  const rendreLignes = (premier) => {
    $('#lignes', root).innerHTML = lignes.length ? lignes.map((c, i) => ligne(c, premier && i === 0).toString()).join('')
      : '<tr><td colspan="4" class="muted center pad">Aucun poisson détecté pour le moment.</td></tr>';
  };

  function rendre() {
    $('#fil-nom', root).textContent = d.nom;
    document.title = `${d.nom} — Drina Intelligente`;
    $('#hero', root).style.setProperty('--c', d.couleur);
    $('#hero', root).innerHTML = html`<span class="hero-bande" aria-hidden="true"></span><div class="dh-corps"><div class="dh-info">
      <p class="eyebrow">Drina n° ${d.id} · ${matLabel(d.materiau)}</p><h1>${d.nom}</h1>
      ${d.description ? html`<p class="lead">${d.description}</p>` : ''}
      <div class="chips">${badgeEtat(d.etat)}
        <span class="chip">${d.sondeActive ? '🛰️ Sonde simulée active' : '📡 Sonde externe (UDP)'}</span>
        <span class="chip">📍 ${coord(d.latitude)}, ${coord(d.longitude)}</span>
        <span class="chip">🗓️ Créée le ${dateCourte(d.creeLe)}</span></div></div>
      <div class="dh-actions">
        <button type="button" class="btn btn-ghost btn-sm" id="modifier">✏️ Modifier</button>
        <button type="button" class="btn btn-ghost btn-sm" id="sonde-btn">${d.sondeActive ? '⏸ Couper la sonde simulée' : '▶ Activer la sonde simulée'}</button>
        <a class="btn btn-ghost btn-sm" href="/api/drinas/${d.id}/export.csv" download>⬇️ Export CSV</a>
        <button type="button" class="btn btn-danger btn-sm" id="supprimer">🗑 Supprimer</button></div></div>`.toString();

    $('#remplissage', root).innerHTML = html`<div class="sc-gauche">
        <header class="card-tete"><h2>Remplissage de la drina</h2>
          <span class="chip">🎯 Seuil d'alerte : ${d.seuil} poissons</span></header>
        ${jauge(d)}
        <p class="small muted">${d.prete ? html`<strong class="txt-or">Ya wkhaya, ija hez drintek !</strong> La drina a atteint son seuil${d.alerteLe ? ' le ' + dateCourte(d.alerteLe) + ' à ' + heure(d.alerteLe) : ''}. Après la récupération, le compteur repart à zéro.`
          : `${d.remplissage} poisson(s) (${poids(d.remplissagePoids)}) depuis la dernière récupération. Le système vous alerte automatiquement à ${d.seuil}.`}</p>
        ${d.de3ech ? html`<p class="small txt-alerte">🦈 <strong>De3ech dans la drina !</strong> Un poisson prédateur (${poids(d.de3ech.poidsGrammes)}) y est depuis ${ilya(d.de3ech.depuis).replace('il y a ', '')} et menace ${d.de3ech.poissonsEnDanger} poisson(s). Viens vite le retirer !</p>` : ''}
        <p class="small ${d.position && d.position.deplacee ? 'txt-alerte' : 'muted'}">${d.position
          ? (d.position.deplacee ? `🚨 Msiba : la drina est à ${d.position.ecartMetres} m de sa place — déplacement ou vol probable !` : `🛰️ GPS : à ${d.position.ecartMetres} m de la position enregistrée — tout est en ordre.`)
          : '🛰️ En attente d\'une position GPS de la sonde…'}</p></div>
      <div class="sc-droite">
        ${d.de3ech ? html`<button type="button" class="btn btn-primary" id="retirer-de3ech">🦈 J'ai retiré le De3ech</button>` : ''}
        <button type="button" class="btn ${d.prete && !d.de3ech ? 'btn-primary' : 'btn-ghost'}" id="recuperer">✅ J'ai récupéré la drina</button>
        <button type="button" class="btn btn-ghost" id="sc-prete" ${d.prete ? 'disabled' : ''}>🎬 Scénario : la drina se remplit</button>
        <button type="button" class="btn btn-ghost" id="sc-de3ech" ${d.de3ech ? 'disabled' : ''}>🦈 Scénario : un De3ech entre dans la drina</button>
        <button type="button" class="btn btn-ghost" id="sc-msiba">🚨 Scénario : on déplace / vole la drina</button>
        <small class="muted">Les scénarios envoient de vraies données (poissons, détection de De3ech et positions GPS en UDP) à travers tout le système : JMS, serveur, alertes, navigateur.</small></div>`.toString();

    const gros = d.plusGros;
    $('#kpis', root).innerHTML = [
      kpi('🐟', 'Poissons détectés', nombre(d.captures), `+${nombre(d.dernieres24h)} sur 24 h`),
      kpi('⚖️', 'Poids total', poids(d.poidsGrammes), `moyenne ${poids(d.poidsMoyenGrammes)}`),
      kpi('⏱️', 'Dernière heure', nombre(d.derniereHeure), 'poissons'),
      kpi('🏆', 'Plus gros poisson', gros ? poids(gros.poidsGrammes) : '—', gros ? gros.especeLabel : 'aucune prise'),
      kpi('⭐', 'Espèces rares', nombre(d.rares), 'détectées'),
      kpi('🕒', 'Dernier signal', d.derniereCapture ? ilya(d.derniereCapture) : '—', d.derniereCapture ? heure(d.derniereCapture) : 'aucun'),
    ].map(String).join('');

    const serie = periode === 'heures'
      ? d.heures.map((h) => ({ etiquette: heureCourte(h.t), valeur: h.nombre, detail: poids(h.poidsGrammes) }))
      : d.jours.map((j) => ({ etiquette: jourCourt(j.t), valeur: j.nombre, detail: poids(j.poidsGrammes) }));
    $('#graphique', root).innerHTML = histogramme(serie, { couleur: d.couleur === '#f3ebf9' ? '#cda6be' : d.couleur, aria: `Poissons de ${d.nom}` });
    $('#especes', root).innerHTML = d.especes.length ? repartition(d.especes, couleurEspece) : '<li class="muted">Aucune espèce détectée pour le moment.</li>';
    $('#coords', root).textContent = `Latitude ${coord(d.latitude)} · Longitude ${coord(d.longitude)}`;
    $('#osm', root).href = `https://www.openstreetmap.org/?mlat=${d.latitude}&mlon=${d.longitude}#map=15/${d.latitude}/${d.longitude}`;
    $('#sonde', root).innerHTML = html`<p class="small">Identifiant de sonde : <strong>#${d.id}</strong>. ${d.sondeActive
      ? 'Le serveur simule cette sonde : un poisson arrive toutes les 2 à 9 secondes.'
      : 'Une sonde externe peut envoyer ses captures en UDP au serveur (port 9876) :'}</p>
      <pre class="code" tabindex="0">${d.id};DORADE;540;${Date.now()}</pre>
      <p class="muted small">Format : <code>idDrina;ESPÈCE;poidsEnGrammes;horodatageMs</code> — ou lancez <code>SimulatorMain</code> du projet.</p>`.toString();
  }
  rendre(); rendreLignes(false);

  const sig = () => `${d.latitude}:${d.longitude}:${d.couleur}`;
  let sigCarte = '';
  const majCarte = () => {
    if (sig() === sigCarte) return; sigCarte = sig();
    if (carte) carte.destroy(); const el = $('#carte', root); el.innerHTML = '';
    carteDrinas(el, [d]).then((c) => { carte = c; });
  };
  majCarte();

  async function rafraichir() { try { d = await api.get(`/api/drinas/${id}`); rendre(); majCarte(); } catch (e) { if (e.status === 404) naviguer('/drinas'); } }
  let attente = null;
  const planifier = () => { clearTimeout(attente); attente = setTimeout(rafraichir, 2000); };

  root.addEventListener('change', (e) => { if (e.target.name === 'periode') { periode = e.target.value; rendre(); } });
  root.addEventListener('click', async (e) => {
    const b = e.target.closest('button'); if (!b) return;
    if (b.id === 'modifier') { const r = await formulaireDrina({ drina: d }); if (r) { toast('Drina mise à jour.', { type: 'ok' }); await rafraichir(); } }
    if (b.id === 'sonde-btn') {
      b.disabled = true;
      try { d = await api.post(`/api/drinas/${id}/simulation`, { actif: !d.sondeActive }); rendre(); toast(d.sondeActive ? 'Sonde simulée activée.' : 'Sonde simulée coupée.', { type: 'info' }); }
      catch (err) { toast(err.message, { type: 'error' }); b.disabled = false; }
    }
    if (b.id === 'recuperer') {
      b.disabled = true;
      try { const r = await api.post(`/api/drinas/${id}/recuperation`); d = r; rendre(); lignes = []; rendreLignes(false); await rafraichir(); }
      catch (err) { toast(err.message, { type: 'error' }); b.disabled = false; }
    }
    if (b.id === 'retirer-de3ech') {
      b.disabled = true;
      try { d = await api.post(`/api/drinas/${id}/de3ech`); rendre(); await rafraichir(); }
      catch (err) { toast(err.message, { type: 'error' }); b.disabled = false; }
    }
    if (['sc-prete', 'sc-de3ech', 'sc-msiba'].includes(b.id)) {
      b.disabled = true;
      try {
        d = await api.post(`/api/drinas/${id}/scenario`, { type: b.id.slice(3) }); rendre();
        toast(b.id === 'sc-prete' ? 'Scénario lancé : les poissons arrivent, l\'alerte partira au seuil.' : b.id === 'sc-de3ech' ? 'Scénario lancé : la sonde détecte un De3ech…' : 'Scénario lancé : la sonde envoie des positions décalées…', { type: 'info' });
      } catch (err) { toast(err.message, { type: 'error' }); b.disabled = false; }
    }
    if (b.id === 'supprimer') {
      const ok = await confirmer({ titre: 'Supprimer cette drina ?', message: `« ${d.nom} » et tout son historique (${nombre(d.captures)} poissons) seront définitivement supprimés.`, bouton: 'Supprimer', danger: true });
      if (ok) { try { await api.del(`/api/drinas/${id}`); toast(`« ${d.nom} » a été supprimée.`, { type: 'ok' }); naviguer('/drinas'); } catch (err) { toast(err.message, { type: 'error' }); } }
    }
    if (b.id === 'plus') {
      b.disabled = true;
      try { lignes = await api.get(`/api/drinas/${id}/captures?limite=200`); rendreLignes(false); b.textContent = `${lignes.length} affichés`; } catch (err) { toast(err.message, { type: 'error' }); b.disabled = false; }
    }
  });

  nettoyages.push(on('alerte', (a) => { if (a.drinaId === id) planifier(); }));
  nettoyages.push(on('capture', (c) => {
    if (c.drinaId !== id) return;
    lignes.unshift(c); if (lignes.length > 200) lignes.length = 200; rendreLignes(true); planifier();
  }));
  const etatLive = (a) => { const l = $('#live', root); if (l) { l.classList.toggle('off', !a); $('b', l).textContent = a ? 'en direct' : 'reconnexion…'; } };
  nettoyages.push(on('direct', etatLive));
  const t1 = setInterval(rafraichir, 30000);
  const t2 = setInterval(() => $$('.kpi small', root).length && rafraichir(), 60000);
  return () => { clearTimeout(attente); clearInterval(t1); clearInterval(t2); nettoyages.forEach((f) => f()); if (carte) carte.destroy(); document.title = 'Drina Intelligente'; };
}
