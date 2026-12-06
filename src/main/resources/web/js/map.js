// Cartes : Leaflet + OpenStreetMap (charge a la demande depuis unpkg).
// Sans connexion Internet, on affiche un apercu schematique des positions : le site reste utilisable.
import { esc } from './util.js';

const LEAFLET = 'https://unpkg.com/leaflet@1.9.4/dist/';
let promesse = null;

export function chargerLeaflet() {
  if (window.L) return Promise.resolve(window.L);
  if (promesse) return promesse;
  promesse = new Promise((resolve) => {
    const css = document.createElement('link');
    css.rel = 'stylesheet'; css.href = LEAFLET + 'leaflet.css';
    document.head.appendChild(css);
    const js = document.createElement('script');
    js.src = LEAFLET + 'leaflet.js';
    js.onload = () => resolve(window.L);
    js.onerror = () => { promesse = null; resolve(null); };
    document.head.appendChild(js);
    setTimeout(() => resolve(window.L || null), 8000);
  });
  return promesse;
}

const pin = (L, couleur) => L.divIcon({
  className: 'pin-wrap', iconSize: [30, 38], iconAnchor: [15, 36], popupAnchor: [0, -32],
  html: `<svg class="pin" width="30" height="38" viewBox="0 0 30 38"><path d="M15 37C15 37 2 24 2 14a13 13 0 0 1 26 0c0 10-13 23-13 23Z" fill="${esc(couleur)}" stroke="#f3ebf9" stroke-width="2"/><circle cx="15" cy="14" r="5" fill="#1a0a18"/></svg>`,
});

/**
 * Carte de plusieurs drinas. drinas : [{id, nom, latitude, longitude, couleur}]
 * Retourne { destroy }.
 */
export async function carteDrinas(conteneur, drinas, { onOuvrir } = {}) {
  const L = await chargerLeaflet();
  if (!conteneur.isConnected) return { destroy() {} };
  if (!L) { apercu(conteneur, drinas, onOuvrir); return { destroy() {} }; }
  const carte = L.map(conteneur, { scrollWheelZoom: false, attributionControl: true }).setView([34.72, 11.18], 11);
  L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 18, attribution: '© OpenStreetMap' }).addTo(carte);
  const bornes = [];
  drinas.forEach((d) => {
    const m = L.marker([d.latitude, d.longitude], { icon: pin(L, d.couleur), title: d.nom }).addTo(carte);
    const pop = document.createElement('div');
    pop.innerHTML = `<strong>${esc(d.nom)}</strong><br>`;
    const lien = document.createElement('a'); lien.href = `#/drinas/${d.id}`; lien.textContent = 'Ouvrir la drina →';
    pop.appendChild(lien); m.bindPopup(pop);
    bornes.push([d.latitude, d.longitude]);
  });
  if (bornes.length > 1) carte.fitBounds(bornes, { padding: [40, 40], maxZoom: 14 });
  else if (bornes.length === 1) carte.setView(bornes[0], 13);
  setTimeout(() => carte.invalidateSize(), 200);
  return { destroy() { carte.remove(); } };
}

/** Apercu schematique : positions relatives, sans fond de carte. */
function apercu(conteneur, drinas, onOuvrir) {
  if (!drinas.length) { conteneur.innerHTML = '<p class="muted center">Aucune drina à afficher.</p>'; return; }
  const lats = drinas.map((d) => d.latitude), lons = drinas.map((d) => d.longitude);
  const [minLa, maxLa, minLo, maxLo] = [Math.min(...lats), Math.max(...lats), Math.min(...lons), Math.max(...lons)];
  const sx = Math.max(maxLo - minLo, 0.01), sy = Math.max(maxLa - minLa, 0.01);
  const pts = drinas.map((d) => {
    const x = 60 + ((d.longitude - minLo) / sx) * 480, y = 40 + (1 - (d.latitude - minLa) / sy) * 200;
    return `<a href="#/drinas/${d.id}"><circle cx="${x}" cy="${y}" r="9" fill="${esc(d.couleur)}" stroke="#f3ebf9" stroke-width="2"/>` +
      `<text x="${x}" y="${y - 15}" text-anchor="middle" class="ax">${esc(d.nom)}</text></a>`;
  }).join('');
  conteneur.innerHTML = `<svg viewBox="0 0 600 280" class="apercu-carte" role="img" aria-label="Positions des drinas (aperçu schématique)">` +
    `<rect x="1" y="1" width="598" height="278" rx="12" fill="none" class="gr"/>${pts}</svg>` +
    `<p class="muted small center">Aperçu schématique — le fond de carte OpenStreetMap nécessite Internet.</p>`;
}

/**
 * Selecteur de position (formulaire de drina). Retourne { setPosition, destroy } ou null si indisponible.
 * onChoix(lat, lon) est appele quand l'utilisateur clique ou deplace le repere.
 */
export async function selecteurPosition(conteneur, { lat, lon, couleur }, onChoix) {
  const L = await chargerLeaflet();
  if (!L || !conteneur.isConnected) return null;
  const carte = L.map(conteneur, { scrollWheelZoom: true }).setView([lat, lon], 12);
  L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 18, attribution: '© OpenStreetMap' }).addTo(carte);
  const repere = L.marker([lat, lon], { icon: pin(L, couleur), draggable: true }).addTo(carte);
  const choisir = (ll) => onChoix(+ll.lat.toFixed(6), +ll.lng.toFixed(6));
  carte.on('click', (e) => { repere.setLatLng(e.latlng); choisir(e.latlng); });
  repere.on('dragend', () => choisir(repere.getLatLng()));
  setTimeout(() => carte.invalidateSize(), 250);
  return {
    setPosition(la, lo) { repere.setLatLng([la, lo]); carte.setView([la, lo], Math.max(carte.getZoom(), 12)); },
    setCouleur(c) { repere.setIcon(pin(L, c)); },
    destroy() { carte.remove(); },
  };
}
