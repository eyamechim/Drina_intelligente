// Carte d'une drina (liste "Mes drinas" et tableau de bord).
import { html, nombre, poids, ilya, matLabel, ETATS } from '../util.js';

export const badgeEtat = (etat) => {
  const e = ETATS[etat] || ETATS.hors_ligne;
  return html`<span class="badge badge-${e.classe}"><i></i>${e.label}</span>`;
};

/** Jauge de remplissage : poissons du cycle en cours / seuil d'alerte. */
export const jauge = (d) => {
  const pct = Math.min(100, Math.round((d.remplissage / Math.max(1, d.seuil)) * 100));
  return html`<div class="jauge${d.prete ? ' prete' : ''}" role="img" aria-label="Remplissage : ${d.remplissage} poissons sur ${d.seuil}">
    <div class="jauge-barre"><span style="width:${pct}%"></span></div>
    <div class="jauge-txt"><b>${d.remplissage}/${d.seuil}</b><span>${d.prete ? 'Prête à récupérer !' : `${pct} % rempli`}</span></div></div>`;
};

export function drinaCard(d) {
  return html`<a class="drina-card" href="#/drinas/${d.id}" style="--c:${d.couleur}" aria-label="Ouvrir la drina ${d.nom}">
    <span class="dc-bande" aria-hidden="true"></span>
    <div class="dc-tete"><h3>${d.nom}</h3>${d.de3ech ? html`<span class="badge badge-danger">🦈 De3ech !</span>` : d.position && d.position.deplacee ? html`<span class="badge badge-danger">🚨 Msiba !</span>` : d.prete ? html`<span class="badge badge-gold">🎣 Prête !</span>` : badgeEtat(d.etat)}</div>
    <p class="dc-desc">${d.description || `${matLabel(d.materiau)} · ${Number(d.latitude).toFixed(3)}, ${Number(d.longitude).toFixed(3)}`}</p>
    ${jauge(d)}
    <dl class="dc-stats">
      <div><dt>Poissons</dt><dd>${nombre(d.captures)}</dd></div>
      <div><dt>Poids</dt><dd>${poids(d.poidsGrammes)}</dd></div>
      <div><dt>Rares</dt><dd>${nombre(d.rares)}</dd></div>
    </dl>
    <p class="dc-pied">${d.derniereCapture ? html`Dernier poisson <time data-ts="${d.derniereCapture}">${ilya(d.derniereCapture)}</time>` : 'Aucun poisson détecté pour le moment'}
      <span class="dc-fleche" aria-hidden="true">→</span></p>
  </a>`;
}
