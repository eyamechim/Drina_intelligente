// Alertes du systeme intelligent : fenetre d'alerte globale (affichee quelle que soit la page),
// notification du navigateur, compteur de non-lues. Types : PRESQUE, PRETE, DE3ECH, RECUPEREE.
import { html, mount, heure } from '../util.js';
import { state, on, emit } from '../state.js';
import { sonAlerte } from '../live.js';
import { toast } from './toast.js';

export const TYPES = {
  PRETE:     { icone: '🎣', titre: 'Drina prête !',       classe: 'prete',  bouton: 'Ouvrir la drina' },
  DE3ECH:    { icone: '🦈', titre: 'De3ech dans la drina !', classe: 'de3ech', bouton: 'Aller la voir' },
  MSIBA:     { icone: '🚨', titre: 'Msiba ! Drina déplacée', classe: 'msiba', bouton: 'Voir la position' },
  DE3ECH_RETIRE: { icone: '✅', titre: 'De3ech retiré',   classe: 'recup',  bouton: 'Voir la drina' },
  MSIBA_FIN: { icone: '🙏', titre: 'Drina retrouvée',     classe: 'recup',  bouton: 'Voir la drina' },
  PRESQUE:   { icone: '👀', titre: 'Bientôt pleine',      classe: 'presque', bouton: 'Voir la drina' },
  RECUPEREE: { icone: '✅', titre: 'Drina récupérée',     classe: 'recup',  bouton: 'Voir la drina' },
};
export const typeAlerte = (t) => TYPES[t] || TYPES.PRESQUE;

/** Carte d'alerte reutilisable (page "Alertes" et fenetre globale). */
export function carteAlerte(a) {
  const t = typeAlerte(a.type);
  return html`<article class="alerte alerte-${t.classe}" style="--c:${a.couleur}">
    <span class="alerte-ico" aria-hidden="true">${t.icone}</span>
    <div class="alerte-corps">
      <header><strong>${t.titre}</strong><span class="alerte-drina">${a.drinaNom}</span><time datetime="${new Date(a.timestamp).toISOString()}">${heure(a.timestamp)}</time></header>
      <p class="alerte-msg">${a.message}</p>
      <p class="alerte-detail">${a.detail}</p>
    </div>
    <a class="btn btn-ghost btn-sm" href="#/drinas/${a.drinaId}">Ouvrir →</a>
  </article>`;
}

let file = []; let ouverte = false;

function afficher(a) {
  const t = typeAlerte(a.type);
  let ov = document.getElementById('alerte-overlay');
  if (!ov) { ov = document.createElement('div'); ov.id = 'alerte-overlay'; document.body.appendChild(ov); }
  ov.className = `alerte-overlay ${t.classe}`;
  ov.setAttribute('role', 'alertdialog'); ov.setAttribute('aria-modal', 'false'); ov.setAttribute('aria-labelledby', 'alerte-titre');
  mount(ov, html`<div class="alerte-boite" style="--c:${a.couleur}">
    <div class="alerte-emoji" aria-hidden="true">${t.icone}</div>
    <p class="eyebrow">${a.drinaNom}</p>
    <h2 id="alerte-titre">${t.titre}</h2>
    <p class="alerte-grand">${a.message}</p>
    <p class="alerte-detail">${a.detail}</p>
    <div class="alerte-actions"><a class="btn btn-primary" href="#/drinas/${a.drinaId}" data-fermer>${t.bouton}</a>
      <button type="button" class="btn btn-ghost" data-fermer>OK, j'ai vu</button></div></div>`);
  ouverte = true;
  const bouton = ov.querySelector('a');
  if (bouton) bouton.focus({ preventScroll: true });
  const fin = () => { ov.remove(); ouverte = false; if (file.length) afficher(file.shift()); };
  ov.querySelectorAll('[data-fermer]').forEach((b) => b.addEventListener('click', fin));
  ov.addEventListener('keydown', (e) => { if (e.key === 'Escape') fin(); });
}

function notificationNavigateur(a) {
  try {
    if (!('Notification' in window) || Notification.permission !== 'granted' || !document.hidden) return;
    new Notification(`${typeAlerte(a.type).titre} — ${a.drinaNom}`, { body: a.message, tag: a.id });
  } catch { /* notifications non supportees */ }
}

/** Demande (une seule fois, sur geste utilisateur) l'autorisation des notifications du navigateur. */
export function autoriserNotifications() {
  try { if ('Notification' in window && Notification.permission === 'default') return Notification.requestPermission(); } catch { /* ignore */ }
  return Promise.resolve();
}

export function demarrerAlertes() {
  on('alerte', (a) => {
    if (['RECUPEREE', 'DE3ECH_RETIRE', 'MSIBA_FIN'].includes(a.type)) { toast(a.message, { type: 'ok', titre: typeAlerte(a.type).icone + ' ' + a.drinaNom, duree: 6000 }); return; }
    state.nonLues++; emit('non-lues', state.nonLues);
    sonAlerte(a.type); notificationNavigateur(a);
    if (a.type === 'PRESQUE') { toast(a.message, { type: 'warn', titre: '👀 ' + a.drinaNom, duree: 8000 }); return; }
    if (ouverte) file.push(a); else afficher(a);
  });
}
