// Fenetre modale accessible : focus pris et rendu, Echap pour fermer, defilement de la page bloque.
const FOCUSABLES = 'a[href],button:not([disabled]),input:not([disabled]),select,textarea,[tabindex]:not([tabindex="-1"])';

/** Retourne { corps, fermer, ferme } ; "ferme" est une promesse resolue a la fermeture. */
export function ouvrirModal({ titre, large = false, classe = '' }) {
  const racine = document.getElementById('modal-root');
  const precedent = document.activeElement;
  const fond = document.createElement('div');
  fond.className = 'modal-fond';
  fond.innerHTML = `<div class="modal ${large ? 'modal-large' : ''} ${classe}" role="dialog" aria-modal="true" aria-labelledby="modal-titre">` +
    `<header class="modal-tete"><h2 id="modal-titre"></h2><button type="button" class="btn-icon" aria-label="Fermer">×</button></header>` +
    `<div class="modal-corps"></div></div>`;
  fond.querySelector('#modal-titre').textContent = titre;
  const dialogue = fond.querySelector('.modal');
  const corps = fond.querySelector('.modal-corps');
  let resoudre; const ferme = new Promise((r) => { resoudre = r; });
  let estFerme = false;

  const fermer = (valeur) => {
    if (estFerme) return; estFerme = true;
    document.removeEventListener('keydown', touche);
    fond.classList.add('sortie');
    document.body.classList.remove('no-scroll');
    setTimeout(() => { fond.remove(); if (precedent && precedent.focus) precedent.focus(); }, 180);
    resoudre(valeur);
  };
  const touche = (e) => {
    if (e.key === 'Escape') { fermer(null); return; }
    if (e.key !== 'Tab') return;
    const f = [...dialogue.querySelectorAll(FOCUSABLES)].filter((x) => x.offsetParent !== null);
    if (!f.length) return;
    const premier = f[0], dernier = f[f.length - 1];
    if (e.shiftKey && document.activeElement === premier) { e.preventDefault(); dernier.focus(); }
    else if (!e.shiftKey && document.activeElement === dernier) { e.preventDefault(); premier.focus(); }
  };
  fond.addEventListener('mousedown', (e) => { if (e.target === fond) fermer(null); });
  fond.querySelector('.modal-tete .btn-icon').addEventListener('click', () => fermer(null));
  document.addEventListener('keydown', touche);
  document.body.classList.add('no-scroll');
  racine.appendChild(fond);
  requestAnimationFrame(() => { const f = dialogue.querySelector(FOCUSABLES + ':not(.btn-icon)'); (f || dialogue).focus(); });
  return { corps, fermer, ferme };
}

/** Confirmation (suppression...) : resout true/false. */
export function confirmer({ titre, message, bouton = 'Confirmer', danger = false }) {
  const m = ouvrirModal({ titre, classe: 'modal-petit' });
  const p = document.createElement('p'); p.className = 'lead'; p.textContent = message;
  const actions = document.createElement('div'); actions.className = 'modal-actions';
  const non = document.createElement('button'); non.type = 'button'; non.className = 'btn btn-ghost'; non.textContent = 'Annuler';
  const oui = document.createElement('button'); oui.type = 'button'; oui.className = `btn ${danger ? 'btn-danger' : 'btn-primary'}`; oui.textContent = bouton;
  non.addEventListener('click', () => m.fermer(false)); oui.addEventListener('click', () => m.fermer(true));
  actions.append(non, oui); m.corps.append(p, actions);
  return m.ferme.then((v) => v === true);
}
