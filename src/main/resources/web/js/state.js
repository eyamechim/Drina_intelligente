// Etat partage : utilisateur connecte, bus d'evenements, reglage du son.
import { stockage } from './util.js';

export const state = { user: null, son: stockage.lire('drina.son', true), direct: false, nonLues: 0 };
export const bus = new EventTarget();
export const emit = (nom, detail) => bus.dispatchEvent(new CustomEvent(nom, { detail }));
export const on = (nom, fn) => { const h = (e) => fn(e.detail); bus.addEventListener(nom, h); return () => bus.removeEventListener(nom, h); };

export function reglerSon(actif) { state.son = actif; stockage.ecrire('drina.son', actif); emit('son', actif); }
