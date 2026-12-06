// Temps reel : un flux Server-Sent Events (/api/events) alimente par JMS cote serveur.
// Chaque capture recue est republiee sur le bus ("capture") ; les pages s'y abonnent.
import { api } from './api.js';
import { emit, state } from './state.js';

let source = null;
let verifie = 0;

export function demarrerDirect() {
  if (source) return;
  source = new EventSource('/api/events');
  source.onopen = () => { state.direct = true; emit('direct', true); };
  source.addEventListener('capture', (e) => {
    try { emit('capture', JSON.parse(e.data)); } catch { /* message invalide ignore */ }
  });
  source.addEventListener('alerte', (e) => {
    try { emit('alerte', JSON.parse(e.data)); } catch { /* message invalide ignore */ }
  });
  source.onerror = async () => {
    state.direct = false; emit('direct', false);
    // session expiree ? on le verifie (au plus une fois par 10 s) pour rediriger vers la connexion
    if (Date.now() - verifie > 10000) { verifie = Date.now(); try { await api.get('/api/auth/me'); } catch { /* 401 geree par api.js */ } }
  };
}

export function arreterDirect() {
  if (source) { source.close(); source = null; }
  state.direct = false; emit('direct', false);
}

// ---------------------------------------------------------------- alerte sonore (especes rares)

let audio = null;
export function bip() {
  if (!state.son) return;
  try {
    audio = audio || new (window.AudioContext || window.webkitAudioContext)();
    const t = audio.currentTime;
    [[784, 0], [1047, 0.14]].forEach(([f, d]) => {
      const o = audio.createOscillator(); const g = audio.createGain();
      o.type = 'sine'; o.frequency.value = f;
      g.gain.setValueAtTime(0.0001, t + d); g.gain.exponentialRampToValueAtTime(0.18, t + d + 0.02);
      g.gain.exponentialRampToValueAtTime(0.0001, t + d + 0.3);
      o.connect(g).connect(audio.destination); o.start(t + d); o.stop(t + d + 0.32);
    });
  } catch { /* son indisponible : sans importance */ }
}

/** Son d'alerte : 'PRETE' = fanfare joyeuse, 'DE3ECH' = bips pressants, 'MSIBA' = sirene d'alarme, 'PRESQUE' = petit ding. */
export function sonAlerte(type) {
  if (!state.son) return;
  try {
    audio = audio || new (window.AudioContext || window.webkitAudioContext)();
    const t = audio.currentTime;
    const notes = type === 'MSIBA' ? [[880, 0], [622, 0.22], [880, 0.44], [622, 0.66]]
      : type === 'DE3ECH' ? [[700, 0], [700, 0.16], [700, 0.32], [1050, 0.5]]
      : type === 'PRETE' ? [[523, 0], [659, 0.12], [784, 0.24], [1047, 0.38]] : [[784, 0]];
    notes.forEach(([f, d]) => {
      const o = audio.createOscillator(); const g = audio.createGain();
      o.type = (type === 'MSIBA' || type === 'DE3ECH') ? 'sawtooth' : 'triangle'; o.frequency.value = f;
      g.gain.setValueAtTime(0.0001, t + d); g.gain.exponentialRampToValueAtTime((type === 'MSIBA' || type === 'DE3ECH') ? 0.12 : 0.2, t + d + 0.03);
      g.gain.exponentialRampToValueAtTime(0.0001, t + d + 0.22);
      o.connect(g).connect(audio.destination); o.start(t + d); o.stop(t + d + 0.25);
    });
  } catch { /* son indisponible : sans importance */ }
}
