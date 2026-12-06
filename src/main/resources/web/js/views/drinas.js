// Mes drinas : liste, creation (formulaire modal).
import { api } from '../api.js';
import { on } from '../state.js';
import { mandala } from '../mandala.js';
import { html, raw, mount, $, $$, ilya } from '../util.js';
import { drinaCard } from '../components/drinaCard.js';
import { formulaireDrina } from '../components/drinaForm.js';
import { toast } from '../components/toast.js';

export default async function drinas({ root, query, naviguer }) {
  let liste = await api.get('/api/drinas');
  let max = 20;

  mount(root, html`<section class="page">
    <header class="page-tete"><div><p class="eyebrow">Mon espace</p><h1>Mes drinas</h1>
      <p class="lead">Créez, personnalisez et suivez chacune de vos nasses.</p></div>
      <button type="button" class="btn btn-primary" id="nouvelle">+ Nouvelle drina</button></header>
    <div id="liste"></div></section>`);

  function rendre() {
    $('#liste', root).innerHTML = liste.length
      ? `<div class="cartes">${liste.map((d) => drinaCard(d).toString()).join('')}</div>`
      : html`<div class="vide-carte"><div aria-hidden="true">${raw(mandala(160, { className: 'tourne lent' }))}</div><h2>Aucune drina pour le moment</h2>
          <p>Une drina = une nasse connectée. Ajoutez la première pour voir arriver ses poissons.</p></div>`.toString();
  }
  rendre();

  async function nouvelle() {
    if (liste.length >= max) { toast(`Limite de ${max} drinas atteinte.`, { type: 'warn' }); return; }
    const dernier = liste[liste.length - 1];
    const d = await formulaireDrina({ position: dernier ? { lat: dernier.latitude + 0.004, lon: dernier.longitude + 0.004 } : null });
    if (d) { toast(`« ${d.nom} » a été créée.`, { type: 'ok', titre: 'Drina créée' }); naviguer(`/drinas/${d.id}`); }
  }
  $('#nouvelle', root).addEventListener('click', nouvelle);
  if (query.get('nouvelle')) { history.replaceState(null, '', '#/drinas'); nouvelle(); }

  const refresh = async () => { try { liste = await api.get('/api/drinas'); rendre(); } catch { /* ignore */ } };
  const t1 = setInterval(refresh, 15000);
  const t2 = setInterval(() => $$('time[data-ts]', root).forEach((t) => { t.textContent = ilya(+t.dataset.ts); }), 10000);
  const off = on('capture', () => { clearTimeout(drinas._t); drinas._t = setTimeout(refresh, 2500); });
  return () => { clearInterval(t1); clearInterval(t2); off(); clearTimeout(drinas._t); };
}
