// Flux "en direct" des poissons detectes. Filtres repris du projet d'origine : toutes / especes rares / > 1 kg.
import { esc, html, poisson, couleurEspece, poids, ilya, heure } from '../util.js';

export function creerFlux(el, { max = 40, montrerDrina = true } = {}) {
  let items = [];
  let filtre = 'toutes';
  let dernier = null;

  const garde = (c) => filtre === 'toutes' || (filtre === 'rares' && c.rare) || (filtre === 'lourds' && c.poidsGrammes > 1000);

  function ligne(c, nouveau) {
    return html`<li class="feed-item${c.rare ? ' rare' : ''}${nouveau ? ' nouveau' : ''}">
      <span class="feed-icon">${poisson(couleurEspece(c.espece), 30)}</span>
      <span class="feed-main"><strong>${c.especeLabel}</strong>${c.rare ? html` <em class="rare-tag">rare</em>` : ''}
        <small>${montrerDrina ? html`<i class="dot" style="background:${c.couleur}"></i>${c.drinaNom} · ` : ''}<time data-ts="${c.timestamp}" title="${heure(c.timestamp)}">${ilya(c.timestamp)}</time></small></span>
      <span class="feed-poids">${poids(c.poidsGrammes)}</span></li>`;
  }

  function rendre() {
    const liste = items.filter(garde).slice(0, max);
    el.innerHTML = liste.length
      ? liste.map((c) => ligne(c, c === dernier).toString()).join('')
      : `<li class="feed-vide">${items.length ? 'Aucun poisson ne correspond à ce filtre.' : 'En attente du prochain poisson…'}</li>`;
    dernier = null;
  }

  return {
    init(liste) { items = liste.slice(); rendre(); },
    ajouter(c) { items.unshift(c); if (items.length > 300) items.length = 300; dernier = c; rendre(); },
    filtrer(f) { filtre = f; rendre(); },
    majTemps() { el.querySelectorAll('time[data-ts]').forEach((t) => { t.textContent = ilya(+t.dataset.ts); }); },
  };
}
