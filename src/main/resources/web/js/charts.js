// Graphiques SVG sans bibliotheque : histogramme responsive (viewBox) + info-bulle accessible.
import { esc, nombre, poids } from './util.js';

/**
 * donnees : [{ etiquette, valeur, detail }]
 * Le dernier groupe (periode en cours) est mis en evidence.
 */
export function histogramme(donnees, { couleur = '#c4163a', aria = 'Histogramme', unite = 'capture' } = {}) {
  const W = 720, H = 220, mg = { g: 34, d: 8, h: 14, b: 26 };
  const max = Math.max(1, ...donnees.map((d) => d.valeur));
  const pas = niveau(max);
  const haut = Math.ceil(max / pas) * pas;
  const iw = W - mg.g - mg.d, ih = H - mg.h - mg.b;
  const bw = iw / donnees.length;
  const y = (v) => mg.h + ih - (v / haut) * ih;

  let grille = '';
  for (let v = 0; v <= haut; v += pas) {
    grille += `<line x1="${mg.g}" x2="${W - mg.d}" y1="${y(v)}" y2="${y(v)}" class="gr${v === 0 ? ' base' : ''}"/>` +
      `<text x="${mg.g - 6}" y="${y(v) + 4}" class="ax" text-anchor="end">${nombre(v)}</text>`;
  }
  const echelle = donnees.length > 12 ? 3 : 1; // une etiquette sur 3 pour 24 barres
  let barres = '';
  donnees.forEach((d, i) => {
    const x = mg.g + i * bw + bw * 0.16, w = bw * 0.68, hh = Math.max(d.valeur > 0 ? 3 : 0, (d.valeur / haut) * ih);
    const dernier = i === donnees.length - 1;
    const titre = `${d.etiquette} : ${nombre(d.valeur)} ${unite}${d.valeur > 1 ? 's' : ''}${d.detail ? ' · ' + d.detail : ''}`;
    barres += `<g class="bar${dernier ? ' now' : ''}" tabindex="0" role="img" aria-label="${esc(titre)}">` +
      `<rect class="hit" x="${mg.g + i * bw}" y="${mg.h}" width="${bw}" height="${ih}"/>` +
      (hh ? `<rect class="b" x="${x}" y="${y(d.valeur)}" width="${w}" height="${hh}" rx="3" fill="${couleur}"/>` : '') +
      `<title>${esc(titre)}</title></g>`;
    if (i % echelle === 0 || dernier) {
      barres += `<text x="${x + w / 2}" y="${H - 8}" class="ax" text-anchor="middle">${esc(d.etiquette)}</text>`;
    }
  });
  return `<svg class="chart" viewBox="0 0 ${W} ${H}" role="group" aria-label="${esc(aria)}" preserveAspectRatio="xMidYMid meet">${grille}${barres}</svg>`;
}

/** Pas "rond" pour l'axe vertical (1, 2, 5, 10, 20, 50...). */
function niveau(max) {
  const cible = max / 4;
  const e = Math.pow(10, Math.floor(Math.log10(Math.max(cible, 1))));
  for (const m of [1, 2, 5, 10]) if (m * e >= cible) return Math.max(1, m * e);
  return 10 * e;
}

/** Barres horizontales de repartition par espece (HTML, s'adapte a tout ecran). */
export function repartition(especes, couleurDe) {
  const total = especes.reduce((s, e) => s + e.nombre, 0);
  if (!total) return '';
  const max = Math.max(...especes.map((e) => e.nombre));
  return especes.map((e) => {
    const pct = Math.round((e.nombre / total) * 100);
    return `<li class="rep"><span class="rep-nom"><i style="background:${esc(couleurDe(e.code))}"></i>${esc(e.label)}${e.rare ? ' <em class="rare-tag">rare</em>' : ''}</span>` +
      `<span class="rep-barre" aria-hidden="true"><b style="width:${(e.nombre / max) * 100}%;background:${esc(couleurDe(e.code))}"></b></span>` +
      `<span class="rep-val"><strong>${nombre(e.nombre)}</strong> · ${pct} % · ${poids(e.poidsGrammes)}</span></li>`;
  }).join('');
}
