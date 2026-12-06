// Notifications ephemeres (coin de l'ecran). Le texte est insere via textContent : aucun risque d'injection.
export function toast(message, { type = 'info', titre = '', duree = 5000 } = {}) {
  const zone = document.getElementById('toasts');
  if (!zone) return;
  const el = document.createElement('div');
  el.className = `toast toast-${type}`;
  el.setAttribute('role', type === 'error' ? 'alert' : 'status');
  if (titre) { const t = document.createElement('strong'); t.textContent = titre; el.appendChild(t); }
  const p = document.createElement('span'); p.textContent = message; el.appendChild(p);
  const x = document.createElement('button'); x.className = 'toast-x'; x.type = 'button'; x.setAttribute('aria-label', 'Fermer'); x.textContent = '×';
  const fermer = () => { el.classList.add('sortie'); setTimeout(() => el.remove(), 250); };
  x.addEventListener('click', fermer); el.appendChild(x);
  zone.appendChild(el);
  while (zone.children.length > 4) zone.firstChild.remove();
  setTimeout(fermer, duree);
}
