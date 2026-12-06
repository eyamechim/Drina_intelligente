// Formulaire de creation / modification d'une drina : nom, description, materiau, couleur, position GPS (carte).
import { api } from '../api.js';
import { html, mount, COULEURS_DRINA, MATERIAUX, coord } from '../util.js';
import { ouvrirModal } from './modal.js';
import { selecteurPosition } from '../map.js';
import { toast } from './toast.js';

const KERKENNAH = { lat: 34.72, lon: 11.18 };

/** Resout avec la drina enregistree par le serveur, ou null si l'utilisateur annule. */
export function formulaireDrina({ drina = null, position = null } = {}) {
  const edition = !!drina;
  const v = drina || { nom: '', description: '', materiau: 'Palmes', couleur: COULEURS_DRINA[0], latitude: (position || KERKENNAH).lat, longitude: (position || KERKENNAH).lon, simulee: true, seuil: 10 };
  const m = ouvrirModal({ titre: edition ? 'Modifier la drina' : 'Nouvelle drina', large: true });

  mount(m.corps, html`
    <form class="form" novalidate>
      <div class="form-grid">
        <div class="form-col">
          <label class="field"><span>Nom de la drina</span>
            <input name="nom" required minlength="2" maxlength="60" value="${v.nom}" placeholder="ex. Drina du Chenal" autocomplete="off"></label>
          <label class="field"><span>Description <em>(facultatif)</em></span>
            <textarea name="description" maxlength="300" rows="3" placeholder="Emplacement, profondeur, remarques…">${v.description}</textarea></label>
          <label class="field"><span>Seuil d'alerte <em>— nombre de poissons à partir duquel la drina est « prête »</em></span>
            <input name="seuil" type="number" min="1" max="500" step="1" required value="${v.seuil ?? 10}"></label>
          <fieldset class="field"><legend>Matériau</legend>
            <div class="segmented">${MATERIAUX.map((x) => html`<label><input type="radio" name="materiau" value="${x.code}" ${x.code === v.materiau ? 'checked' : ''}><span>${x.label}</span></label>`)}</div></fieldset>
          <fieldset class="field"><legend>Couleur d'identification</legend>
            <div class="swatches">${COULEURS_DRINA.map((c) => html`<label title="${c}"><input type="radio" name="couleur" value="${c}" ${c.toLowerCase() === v.couleur.toLowerCase() ? 'checked' : ''}><span style="background:${c}"></span></label>`)}</div></fieldset>
          ${edition ? '' : html`<label class="check"><input type="checkbox" name="simulee" ${v.simulee ? 'checked' : ''}>
            <span><strong>Activer une sonde simulée</strong><small>Le serveur simule les poissons qui entrent dans cette drina (idéal pour la démonstration).</small></span></label>`}
        </div>
        <div class="form-col">
          <div class="field"><span>Position GPS <em>— cliquez sur la carte ou déplacez le repère</em></span>
            <div id="sel-carte" class="map map-form"><p class="muted small center pad">Chargement de la carte…</p></div></div>
          <div class="form-duo">
            <label class="field"><span>Latitude</span><input name="latitude" type="number" step="any" min="-90" max="90" required value="${v.latitude}"></label>
            <label class="field"><span>Longitude</span><input name="longitude" type="number" step="any" min="-180" max="180" required value="${v.longitude}"></label>
          </div>
          <button type="button" class="btn btn-ghost btn-sm" id="ma-position">📍 Utiliser ma position</button>
        </div>
      </div>
      <p class="form-erreur" role="alert" hidden></p>
      <div class="modal-actions">
        <button type="button" class="btn btn-ghost" data-annuler>Annuler</button>
        <button type="submit" class="btn btn-primary">${edition ? 'Enregistrer' : 'Créer la drina'}</button>
      </div>
    </form>`);

  const form = m.corps.querySelector('form');
  const erreur = form.querySelector('.form-erreur');
  const lat = form.elements.latitude, lon = form.elements.longitude;
  let carte = null;

  const couleurChoisie = () => form.elements.couleur.value;
  selecteurPosition(form.querySelector('#sel-carte'), { lat: +lat.value, lon: +lon.value, couleur: v.couleur }, (la, lo) => { lat.value = la; lon.value = lo; })
    .then((c) => {
      carte = c;
      if (!c) form.querySelector('#sel-carte').innerHTML = '<p class="muted small center pad">Carte indisponible hors connexion : saisissez la latitude et la longitude.</p>';
    });
  const deplacer = () => { if (carte && lat.value !== '' && lon.value !== '' && !isNaN(+lat.value) && !isNaN(+lon.value)) carte.setPosition(+lat.value, +lon.value); };
  lat.addEventListener('change', deplacer); lon.addEventListener('change', deplacer);
  form.querySelectorAll('input[name=couleur]').forEach((r) => r.addEventListener('change', () => carte && carte.setCouleur(couleurChoisie())));

  form.querySelector('#ma-position').addEventListener('click', () => {
    if (!navigator.geolocation) { toast("La géolocalisation n'est pas disponible sur cet appareil.", { type: 'error' }); return; }
    navigator.geolocation.getCurrentPosition((p) => {
      lat.value = +p.coords.latitude.toFixed(6); lon.value = +p.coords.longitude.toFixed(6); deplacer();
    }, () => toast("Impossible d'obtenir votre position (autorisation refusée ?).", { type: 'error' }), { timeout: 8000 });
  });
  form.querySelector('[data-annuler]').addEventListener('click', () => m.fermer(null));

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    erreur.hidden = true;
    const f = form.elements;
    const corps = {
      nom: f.nom.value.trim(), description: f.description.value.trim(), materiau: f.materiau.value, couleur: f.couleur.value,
      seuil: Math.round(+f.seuil.value),
      latitude: f.latitude.value === '' ? NaN : +f.latitude.value, longitude: f.longitude.value === '' ? NaN : +f.longitude.value,
    };
    if (!Number.isInteger(corps.seuil) || corps.seuil < 1 || corps.seuil > 500) { return montrer('Le seuil d\'alerte doit être un nombre entier entre 1 et 500.'); }
    if (corps.nom.length < 2) { return montrer('Le nom doit contenir au moins 2 caractères.'); }
    if (!Number.isFinite(corps.latitude) || !Number.isFinite(corps.longitude)) { return montrer('Indiquez une latitude et une longitude valides.'); }
    if (!edition) corps.simulee = f.simulee.checked;
    const bouton = form.querySelector('[type=submit]'); bouton.disabled = true;
    try {
      const res = edition ? await api.put(`/api/drinas/${drina.id}`, corps) : await api.post('/api/drinas', corps);
      if (res.avertissement) toast(res.avertissement, { type: 'warn', titre: 'Attention' });
      m.fermer(res);
    } catch (err) { bouton.disabled = false; montrer(err.message); }
  });
  function montrer(msg) { erreur.textContent = msg; erreur.hidden = false; }

  return m.ferme.then((res) => { if (carte) carte.destroy(); return res; });
}
