// Connexion et inscription : formulaires relies a /api/auth/*.
import { api } from '../api.js';
import { state } from '../state.js';
import { mandala } from '../mandala.js';
import { html, raw, mount } from '../util.js';
import { demarrerDirect } from '../live.js';
import { emit } from '../state.js';

export default function authView(mode) {
  return async function ({ root, query, naviguer }) {
    const inscription = mode === 'register';
    mount(root, html`
    <section class="auth">
      <aside class="auth-visuel" aria-hidden="true">
        <div class="auth-motif">${raw(mandala(440, { className: 'tourne lent' }))}</div>
        <blockquote>« La mer donne, la drina garde. »<cite>Proverbe de pêcheur, Kerkennah</cite></blockquote>
      </aside>
      <div class="auth-formulaire">
        <p class="eyebrow">${inscription ? 'Nouveau compte' : 'Bon retour'}</p>
        <h1>${inscription ? 'Rejoignez les pêcheurs connectés' : 'Connexion à votre espace'}</h1>
        <form class="form" novalidate>
          ${inscription ? html`<label class="field"><span>Nom</span><input name="nom" autocomplete="name" required minlength="2" maxlength="60" placeholder="Votre nom"></label>` : ''}
          <label class="field"><span>Adresse email</span><input name="email" type="email" autocomplete="email" required placeholder="vous@exemple.tn"></label>
          <label class="field"><span>Mot de passe</span>
            <span class="champ-mdp"><input name="password" type="password" autocomplete="${inscription ? 'new-password' : 'current-password'}" required minlength="6" placeholder="${inscription ? '6 caractères minimum' : 'Votre mot de passe'}">
            <button type="button" class="btn-oeil" aria-label="Afficher le mot de passe">Afficher</button></span></label>
          <p class="form-erreur" role="alert" hidden></p>
          <button class="btn btn-primary btn-lg btn-block" type="submit">${inscription ? 'Créer mon compte' : 'Se connecter'}</button>
        </form>
        <p class="auth-alt">${inscription
          ? html`Déjà inscrit ? <a href="#/connexion">Se connecter</a>`
          : html`Pas encore de compte ? <a href="#/inscription">Créer un compte</a>`}</p>
        ${inscription ? '' : html`<div class="demo-box"><strong>Compte de démonstration</strong>
          <span>ali@drina.tn · mot de passe : ali123</span><button type="button" class="btn btn-ghost btn-sm" id="demo">Remplir</button></div>`}
      </div>
    </section>`);

    const form = root.querySelector('form');
    const erreur = form.querySelector('.form-erreur');
    const montrer = (m) => { erreur.textContent = m; erreur.hidden = false; };

    form.querySelector('.btn-oeil').addEventListener('click', (e) => {
      const champ = form.elements.password; const cache = champ.type === 'password';
      champ.type = cache ? 'text' : 'password'; e.currentTarget.textContent = cache ? 'Masquer' : 'Afficher';
      e.currentTarget.setAttribute('aria-label', cache ? 'Masquer le mot de passe' : 'Afficher le mot de passe');
    });
    const demo = root.querySelector('#demo');
    if (demo) demo.addEventListener('click', () => { form.elements.email.value = 'ali@drina.tn'; form.elements.password.value = 'ali123'; form.elements.email.focus(); });

    form.addEventListener('submit', async (e) => {
      e.preventDefault(); erreur.hidden = true;
      const f = form.elements;
      const email = f.email.value.trim();
      if (inscription && f.nom.value.trim().length < 2) return montrer('Indiquez votre nom (2 caractères minimum).');
      if (!email.includes('@')) return montrer('Adresse email invalide.');
      if (f.password.value.length < (inscription ? 6 : 1)) return montrer(inscription ? 'Le mot de passe doit contenir au moins 6 caractères.' : 'Saisissez votre mot de passe.');
      const bouton = form.querySelector('[type=submit]'); bouton.disabled = true;
      try {
        const user = inscription
          ? await api.post('/api/auth/register', { nom: f.nom.value.trim(), email, password: f.password.value })
          : await api.post('/api/auth/login', { email, password: f.password.value });
        state.user = user; demarrerDirect(); emit('utilisateur', user);
        const suite = query.get('suite');
        naviguer(suite && suite.startsWith('/') ? suite : '/tableau-de-bord');
      } catch (err) { bouton.disabled = false; montrer(err.message); }
    });
    form.querySelector('input').focus();
  };
}
