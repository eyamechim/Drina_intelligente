// Profil : nom, mot de passe, preferences.
import { api } from '../api.js';
import { state, emit, reglerSon } from '../state.js';
import { html, mount, dateCourte, $ } from '../util.js';
import { toast } from '../components/toast.js';

export default async function profil({ root }) {
  let p = await api.get('/api/auth/me');
  mount(root, html`<section class="page page-etroite">
    <header class="page-tete"><div><p class="eyebrow">Mon compte</p><h1>Profil</h1><p class="lead">Membre depuis le ${dateCourte(p.creeLe)} · ${p.nombreDrinas}/${p.maxDrinas} drinas</p></div></header>
    <article class="card"><header class="card-tete"><h2>Informations</h2></header>
      <form class="form" id="f-nom" novalidate>
        <label class="field"><span>Adresse email</span><input value="${p.email}" disabled></label>
        <label class="field"><span>Nom</span><input name="nom" value="${p.nom}" required minlength="2" maxlength="60" autocomplete="name"></label>
        <p class="form-erreur" role="alert" hidden></p><div><button class="btn btn-primary" type="submit">Enregistrer</button></div></form></article>
    <article class="card"><header class="card-tete"><h2>Changer le mot de passe</h2></header>
      <form class="form" id="f-mdp" novalidate>
        <label class="field"><span>Mot de passe actuel</span><input name="actuel" type="password" autocomplete="current-password" required></label>
        <label class="field"><span>Nouveau mot de passe</span><input name="nouveau" type="password" autocomplete="new-password" required minlength="6"></label>
        <p class="form-erreur" role="alert" hidden></p><div><button class="btn btn-primary" type="submit">Mettre à jour</button></div></form></article>
    <article class="card"><header class="card-tete"><h2>Préférences</h2></header>
      <label class="check"><input type="checkbox" id="son" ${state.son ? 'checked' : ''}><span><strong>Alerte sonore</strong><small>Un bip lorsqu'une espèce rare (ex. mérou) entre dans une de vos drinas.</small></span></label></article>
  </section>`);

  const lier = (formId, action) => {
    const f = $(formId, root), err = $('.form-erreur', f);
    f.addEventListener('submit', async (e) => {
      e.preventDefault(); err.hidden = true; const b = $('[type=submit]', f); b.disabled = true;
      try { await action(f.elements); } catch (x) { err.textContent = x.message; err.hidden = false; }
      b.disabled = false;
    });
  };
  lier('#f-nom', async (el) => {
    state.user = await api.put('/api/auth/me', { nom: el.nom.value.trim() }); emit('utilisateur', state.user);
    toast('Nom mis à jour.', { type: 'ok' });
  });
  lier('#f-mdp', async (el) => {
    await api.post('/api/auth/password', { actuel: el.actuel.value, nouveau: el.nouveau.value });
    el.actuel.value = ''; el.nouveau.value = ''; toast('Mot de passe modifié.', { type: 'ok' });
  });
  $('#son', root).addEventListener('change', (e) => reglerSon(e.target.checked));
}
