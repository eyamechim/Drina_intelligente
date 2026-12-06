// Page "Alertes" : historique des alertes du systeme (drina prete, De3ech...) + explication des types.
import { api } from '../api.js';
import { state, on, emit } from '../state.js';
import { html, mount, $ } from '../util.js';
import { carteAlerte, autoriserNotifications } from '../components/alertes.js';

export default async function alertesPage({ root }) {
  let liste = await api.get('/api/alertes');
  state.nonLues = 0; emit('non-lues', 0);

  mount(root, html`<section class="page">
    <header class="page-tete"><div><p class="eyebrow">Notifications</p><h1>Alertes</h1>
      <p class="lead">Le système surveille vos drinas jour et nuit et vous prévient — à sa façon.</p></div>
      <button type="button" class="btn btn-ghost btn-sm" id="notif">🔔 Activer les notifications du navigateur</button></header>
    <div class="alertes-types">
      <div class="alerte-type prete"><span aria-hidden="true">🎣</span><div><strong>Drina prête</strong><small>Le nombre de poissons atteint le seuil réglé pour la drina.</small></div></div>
      <div class="alerte-type de3ech"><span aria-hidden="true">🦈</span><div><strong>De3ech</strong><small>Un poisson prédateur est entré dans la drina et mange les autres : viens vite le retirer.</small></div></div>
      <div class="alerte-type msiba"><span aria-hidden="true">🚨</span><div><strong>Msiba</strong><small>Le GPS de la sonde signale la drina à plus de 50 m de sa place : déplacement anormal ou vol.</small></div></div>
      <div class="alerte-type presque"><span aria-hidden="true">👀</span><div><strong>Bientôt pleine</strong><small>80 % du seuil atteint : préparez le bateau.</small></div></div>
    </div>
    <div id="liste" class="alertes-liste"></div></section>`);

  const rendre = () => {
    $('#liste', root).innerHTML = liste.length ? liste.map((a) => carteAlerte(a).toString()).join('')
      : '<div class="vide-carte"><h2>Aucune alerte pour le moment</h2><p>Tout est calme en mer. Lancez un scénario depuis la page d\'une drina pour voir le système réagir.</p></div>';
  };
  rendre();
  $('#notif', root).addEventListener('click', async () => { await autoriserNotifications(); $('#notif', root).textContent = '🔔 Notifications demandées'; });
  const off = on('alerte', (a) => { if (['RECUPEREE', 'DE3ECH_RETIRE', 'MSIBA_FIN'].includes(a.type)) return; liste.unshift(a); rendre(); state.nonLues = 0; emit('non-lues', 0); });
  return off;
}
