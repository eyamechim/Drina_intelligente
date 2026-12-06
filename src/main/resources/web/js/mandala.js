// Generateur du mandala (motif de la banniere) : SVG pur, dans la palette du tissu de reference.
// Anneaux concentriques : frange de petales rouges, disque noir, fleurs blanches, couronne de petales,
// bandeau de festons blancs, coeur rouge. Tout est calcule : aucune image a charger.

const C = {
  crimson: '#9d0221', wine: '#570219', ink: '#2a0d27', night: '#1a0a18', paper: '#f3ebf9', rose: '#8a1c3d',
};

const rad = (d) => (d * Math.PI) / 180;
const f = (n) => Math.round(n * 100) / 100;

/** Petale (goutte) pointant vers le haut, longueur L, demi-largeur W. */
const petal = (L, W) =>
  `M0 0C${f(W)} ${f(-L * 0.12)} ${f(W)} ${f(-L * 0.62)} 0 ${f(-L)}C${f(-W)} ${f(-L * 0.62)} ${f(-W)} ${f(-L * 0.12)} 0 0Z`;

/** n copies d'une forme placees sur un cercle de rayon r (la forme pointe vers l'exterieur). */
function ring(n, r, shape, fill, offset = 0, extra = '') {
  let out = '';
  for (let i = 0; i < n; i++) {
    const a = offset + (360 / n) * i;
    out += `<g transform="rotate(${f(a)}) translate(0 ${f(-r)})"><path d="${shape}" fill="${fill}" ${extra}/></g>`;
  }
  return out;
}

function dots(n, r, size, fill, offset = 0) {
  let out = '';
  for (let i = 0; i < n; i++) {
    const a = rad(offset + (360 / n) * i);
    out += `<circle cx="${f(Math.sin(a) * r)}" cy="${f(-Math.cos(a) * r)}" r="${size}" fill="${fill}"/>`;
  }
  return out;
}

/** Fleur blanche : 8 grands petales autour d'un coeur rouge, tige a feuilles tournee vers le centre. */
function flower(angle, r) {
  const leaf = (rot, s, y) =>
    `<g transform="translate(0 ${y}) scale(${s}) rotate(${rot})"><path d="${petal(11, 4.2)}" fill="${C.paper}"/></g>`;
  const stem =
    `<path d="M0 10 L0 27" stroke="${C.paper}" stroke-width="2" stroke-linecap="round"/>` +
    leaf(150, 0.8, 14) + leaf(-150, 0.8, 14) + leaf(150, 0.62, 21) + leaf(-150, 0.62, 21);
  const petals = ring(8, 0, petal(14, 4.9), C.paper, 0) + ring(8, 0, petal(8.5, 2), C.crimson, 22.5);
  return (
    `<g transform="rotate(${angle}) translate(0 ${-r})">` +
    stem + petals +
    `<circle r="7.4" fill="${C.paper}"/><circle r="5.8" fill="${C.crimson}"/>` +
    `<circle r="3" fill="${C.paper}"/><circle r="1.3" fill="${C.crimson}"/></g>`
  );
}

/** Bouquet rouge entre deux fleurs blanches : rosace a lobes arrondis + grande feuille. */
function bloom(angle, r) {
  let out = `<g transform="rotate(${angle}) translate(0 ${-r})">`;
  out += `<g transform="rotate(180)"><path d="${petal(17, 5)}" fill="${C.crimson}"/></g>`;
  out += ring(12, 0, petal(11.5, 4.3), C.crimson, 0);
  out += `<circle r="7.2" fill="${C.crimson}"/>`;
  out += `<circle r="4.2" fill="${C.night}"/><circle r="2.6" fill="${C.paper}"/><circle r="1" fill="${C.crimson}"/>`;
  return out + '</g>';
}

/** Mandala complet. size = taille en px. simple = version allegee (logo, favicon). */
export function mandala(size = 400, { simple = false, className = '' } = {}) {
  let g = '';
  // frange externe : couronne dense de petales rouges sur fond vin
  g += `<circle r="99" fill="${C.wine}"/>`;
  g += ring(simple ? 20 : 44, simple ? 78 : 78, petal(simple ? 21 : 21, simple ? 7 : 7.4), C.crimson, 0);
  g += ring(simple ? 20 : 44, simple ? 87 : 87, petal(simple ? 8 : 9, simple ? 2.4 : 2.6), C.paper, 0, 'opacity=".85"');
  g += `<circle r="86" fill="${C.night}"/>`;
  g += `<circle r="86" fill="none" stroke="${C.paper}" stroke-width="1.6"/>`;
  if (!simple) g += dots(72, 81.5, 1.15, C.paper, 0);

  if (!simple) {
    for (let i = 0; i < 8; i++) g += bloom(i * 45 + 22.5, 62);
    for (let i = 0; i < 8; i++) g += flower(i * 45, 61);
  } else {
    for (let i = 0; i < 8; i++) g += `<circle cx="${f(Math.sin(rad(i * 45)) * 62)}" cy="${f(-Math.cos(rad(i * 45)) * 62)}" r="9" fill="${C.paper}"/>`;
    for (let i = 0; i < 8; i++) g += `<circle cx="${f(Math.sin(rad(i * 45 + 22.5)) * 64)}" cy="${f(-Math.cos(rad(i * 45 + 22.5)) * 64)}" r="8" fill="${C.crimson}"/>`;
  }

  // grande couronne de petales rouges + dentelle blanche
  g += `<circle r="47" fill="${C.night}"/>`;
  if (!simple) g += dots(36, 45.2, 1.5, C.paper, 0);
  g += `<circle r="42" fill="${C.wine}"/>`;
  g += ring(simple ? 16 : 32, 42, petal(simple ? 20 : 19, simple ? 8 : 6), C.crimson, 0);
  g += `<circle r="25" fill="${C.night}"/>`;
  // bandeau de festons blancs
  g += dots(simple ? 20 : 40, 28.2, 1.9, C.paper, 0);
  g += `<circle r="25" fill="none" stroke="${C.paper}" stroke-width="1.2"/>`;
  g += ring(simple ? 14 : 28, 24.4, petal(6, 2), C.paper, 0);
  g += `<circle r="17.5" fill="${C.ink}"/>`;
  g += dots(simple ? 12 : 24, 15.2, 1.15, C.paper, 0);
  g += `<circle r="12" fill="${C.crimson}"/>`;
  g += `<circle r="9.6" fill="none" stroke="${C.paper}" stroke-width=".8" stroke-dasharray="1.5 1.9"/>`;
  g += `<circle r="5.4" fill="${C.wine}"/><circle r="2.3" fill="${C.paper}"/>`;

  return (
    `<svg class="mandala ${className}" width="${size}" height="${size}" viewBox="-100 -100 200 200" ` +
    `role="img" aria-label="Motif traditionnel en mandala rouge, blanc et noir">${g}</svg>`
  );
}

/** Petit logo rond (en-tete). */
export const logo = (size = 38) => mandala(size, { simple: true, className: 'mandala-logo' });
