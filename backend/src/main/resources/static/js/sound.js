/*
 * Ton für die Spielansicht: Hintergrundmusik während die Wörter erscheinen, später auch Effektsounds.
 *
 * Ergebnis: Während die Lösung einer Runde und der Endstand angezeigt werden, läuft SOUND_FILES.result als Loop.
 *
 * Musik: Pro Rätsel wird zufällig genau ein Loop aus SOUND_FILES.music gewählt (nie derselbe wie im
 * vorigen Rätsel) und die ganze Runde über lückenlos wiederholt. Beim Buzzern blendet sie aus; läuft die
 * Runde nach einer falschen Antwort weiter, kommt derselbe Loop wieder. Bei Lösung und Endstand wird auf
 * den Ergebnis-Loop umgeblendet.
 *
 * Effekte: Einen neuen Effekt einbauen = Datei nach sounds/fx/ legen und unten in SOUND_FILES.fx eintragen.
 * Solange ein Eintrag null ist, bleibt der Effekt stumm. Ausgelöst werden sie in SoundDirector.update().
 *
 * Browser spielen Ton erst nach einer Benutzeraktion (Klick/Taste) ab. Bis dahin blinkt der Ton-Knopf.
 */
'use strict';

const SOUND_FILES = {
  music: [
    'sounds/music/clock-ticking.mp3',
    'sounds/music/dreamtime-loop.mp3',
    'sounds/music/heartbeat-loop.mp3',
  ],
  result: 'sounds/music/epic-cinematic-result.mp3', // Loop zur Lösungsanzeige und zum Endstand
  fx: {
    buzzer: 'sounds/fx/buzzer-alarm.mp3', // jemand hat gebuzzert
    correct: null,    // richtige Antwort
    wrong: null,      // falsche oder zu späte Antwort
    unsolved: null,   // Runde endet, niemand hat es erraten
    final: null,      // Endabrechnung
  },
};

const MUSIC_FADE_SECONDS = 0.6;

/** Relative Lautstärke einzelner Loops (Standard 1). Ergebnismusik um 30 % leiser (Wunsch Christian). */
const TRACK_VOLUME = {
  [SOUND_FILES.result]: 0.7,
};

/**
 * Ton an/aus je Seite: eigener Speicherplatz, damit z. B. Spielleitung und Großbildschirm im selben Browser
 * unabhängig voneinander sind. mutedByDefault gilt, solange auf der Seite noch nichts umgeschaltet wurde.
 */
const SOUND_PAGES = {
  HOST: { mutedKey: 'sound:muted:host', mutedByDefault: true },
  SCREEN: { mutedKey: 'sound:muted:screen', mutedByDefault: false },
  PLAYER: { mutedKey: 'sound:muted', mutedByDefault: false },
};

const Sound = {
  ctx: null,
  master: null,
  musicGain: null,
  fxGain: null,
  buffers: new Map(),          // url -> Promise<AudioBuffer|null>
  musicUrl: null,            // was gerade laufen soll (null = still)
  musicSource: null,         // { source, gain } des laufenden Loops
  track: null,               // Loop des aktuellen Rätsels
  trackRound: null,
  musicToken: 0,
  listeners: new Set(),

  settings: {
    muted: false, // wird in usePage() gesetzt
    volume: Number(localStorage.getItem('sound:volume') ?? 0.6),
  },

  page: SOUND_PAGES.PLAYER,

  /** Lädt die Ton-Einstellung der Seite; role: PLAYER, HOST oder SCREEN */
  usePage(role) {
    this.page = SOUND_PAGES[role] || SOUND_PAGES.PLAYER;
    const stored = localStorage.getItem(this.page.mutedKey);
    this.settings.muted = stored === null ? this.page.mutedByDefault : stored === '1';
    this.applyVolume();
    this.notify();
  },

  init() {
    if (this.ctx) return;
    const Ctx = window.AudioContext || window.webkitAudioContext;
    if (!Ctx) return;
    this.ctx = new Ctx();
    this.master = this.ctx.createGain();
    this.master.connect(this.ctx.destination);
    this.musicGain = this.ctx.createGain();
    this.musicGain.connect(this.master);
    this.fxGain = this.ctx.createGain();
    this.fxGain.connect(this.master);
    this.applyVolume();
    this.ctx.addEventListener('statechange', () => this.notify());
    // Autoplay-Sperre: bei der ersten Benutzeraktion entsperren
    const unlock = () => this.ctx.resume().then(() => {
      if (this.ctx.state === 'running') {
        ['pointerdown', 'keydown', 'touchend'].forEach(ev => document.removeEventListener(ev, unlock, true));
      }
    });
    ['pointerdown', 'keydown', 'touchend'].forEach(ev => document.addEventListener(ev, unlock, true));
    [...SOUND_FILES.music, SOUND_FILES.result, ...Object.values(SOUND_FILES.fx)].forEach(url => url && this.load(url)); // vorladen
  },

  get blocked() { return !!this.ctx && this.ctx.state !== 'running'; },

  onChange(fn) { this.listeners.add(fn); },
  notify() { this.listeners.forEach(fn => fn()); },

  setMuted(muted) {
    this.settings.muted = muted;
    localStorage.setItem(this.page.mutedKey, muted ? '1' : '0');
    this.applyVolume();
    if (this.ctx) this.ctx.resume();
    this.notify();
  },

  setVolume(volume) {
    this.settings.volume = Math.min(1, Math.max(0, volume));
    localStorage.setItem('sound:volume', String(this.settings.volume));
    this.applyVolume();
  },

  applyVolume() {
    if (!this.master) return;
    const v = this.settings.muted ? 0 : this.settings.volume;
    this.master.gain.setTargetAtTime(v * v, this.ctx.currentTime, 0.05); // quadratisch klingt gleichmäßiger
  },

  load(url) {
    if (!this.buffers.has(url)) {
      this.buffers.set(url, fetch(url)
        .then(res => res.ok ? res.arrayBuffer() : Promise.reject(new Error(res.status)))
        .then(data => this.ctx.decodeAudioData(data))
        .catch(err => { console.warn('Sound nicht ladbar:', url, err); return null; }));
    }
    return this.buffers.get(url);
  },

  /** Wählt für ein neues Rätsel zufällig einen Loop, nie denselben wie zuletzt. */
  chooseTrack(roundKey) {
    if (roundKey === this.trackRound) return;
    this.trackRound = roundKey;
    const all = SOUND_FILES.music;
    const choices = all.length > 1 ? all.filter(t => t !== this.track) : all;
    this.track = choices[Math.floor(Math.random() * choices.length)];
  },

  /**
   * Spielt url als Endlos-Loop (mit Überblendung) oder blendet mit null aus.
   * Mehrfachaufrufe mit derselben url sind harmlos, der Loop läuft dann einfach weiter.
   */
  music(url) {
    this.init();
    if (!this.ctx || url === this.musicUrl) return;
    this.musicUrl = url;
    const token = ++this.musicToken;
    this.fadeOutMusic();
    if (url) this.startLoop(url, token);
  },

  fadeOutMusic() {
    const current = this.musicSource;
    this.musicSource = null;
    if (!current) return;
    const now = this.ctx.currentTime;
    const gain = current.gain.gain;
    gain.cancelScheduledValues(now);
    gain.setValueAtTime(gain.value, now);
    gain.linearRampToValueAtTime(0, now + MUSIC_FADE_SECONDS);
    try { current.source.stop(now + MUSIC_FADE_SECONDS + 0.05); } catch (e) { /* schon gestoppt */ }
  },

  async startLoop(url, token) {
    const buffer = await this.load(url);
    if (token !== this.musicToken || !buffer) return;
    const gain = this.ctx.createGain();
    gain.connect(this.musicGain);
    const source = this.ctx.createBufferSource();
    source.buffer = buffer;
    source.loop = true; // lückenlos wiederholen, bis die Musik ausgeblendet wird
    source.connect(gain);
    const now = this.ctx.currentTime;
    gain.gain.setValueAtTime(0, now);
    gain.gain.linearRampToValueAtTime(TRACK_VOLUME[url] ?? 1, now + MUSIC_FADE_SECONDS);
    source.start(now);
    this.musicSource = { source, gain };
  },

  /** Spielt einen Effekt aus SOUND_FILES.fx, falls hinterlegt. */
  async effect(name) {
    this.init();
    const url = SOUND_FILES.fx[name];
    if (!this.ctx || !url) return;
    const buffer = await this.load(url);
    if (!buffer) return;
    const source = this.ctx.createBufferSource();
    source.buffer = buffer;
    source.connect(this.fxGain);
    source.start();
  },
};

/** Übersetzt Spielzustände in Musik an/aus und Effekte. */
class SoundDirector {
  constructor() {
    this.last = null;
  }

  update(game) {
    const round = game.state === 'FINISHED' ? null : game.round;
    const phase = game.state === 'FINISHED' ? 'FINISHED' : (round ? round.phase : 'NONE');
    const wrongKey = round && round.lastWrong ? `${round.key}|${round.lastWrong.name}|${round.lastWrong.answer}` : null;
    const now = { phase, roundKey: round && round.key, wrongKey };
    const prev = this.last;
    this.last = now;

    if (round) Sound.chooseTrack(round.key);
    Sound.music(phase === 'REVEALING' ? Sound.track
      : (phase === 'RESOLVED' || phase === 'FINISHED') ? SOUND_FILES.result : null);
    if (!prev) return; // erster Zustand nach (Neu-)Laden: keine Effekte nachholen

    if (phase !== prev.phase || now.roundKey !== prev.roundKey) {
      if (phase === 'BUZZED') Sound.effect('buzzer');
      else if (phase === 'RESOLVED') Sound.effect(round.result && round.result.team !== null ? 'correct' : 'unsolved');
      else if (phase === 'FINISHED') Sound.effect('final');
    }
    if (wrongKey && wrongKey !== prev.wrongKey) Sound.effect('wrong');
  }
}

/** Ton-Knopf mit Lautstärkeregler; gibt das Element zurück. */
function createSoundControl() {
  const el = document.createElement('span');
  el.className = 'sound-control';
  el.innerHTML = `
    <button type="button" class="sound-toggle secondary" title="Ton an/aus"></button>
    <input type="range" class="sound-volume" min="0" max="100" step="5" title="Lautstärke" aria-label="Lautstärke">`;
  const button = el.querySelector('button');
  const slider = el.querySelector('input');
  slider.value = Math.round(Sound.settings.volume * 100);
  const refresh = () => {
    const muted = Sound.settings.muted;
    const blocked = !muted && Sound.blocked;
    button.textContent = muted ? '🔇' : (blocked ? '🔈 Ton an?' : '🔊');
    button.classList.toggle('blocked', blocked);
    button.title = blocked ? 'Klicken, damit der Browser Ton abspielen darf' : (muted ? 'Ton einschalten' : 'Ton ausschalten');
    slider.disabled = muted;
  };
  button.addEventListener('click', () => {
    button.blur(); // Leertaste bleibt für den Buzzer
    Sound.init();
    if (Sound.blocked && !Sound.settings.muted) Sound.ctx.resume();
    else Sound.setMuted(!Sound.settings.muted);
  });
  slider.addEventListener('input', () => Sound.setVolume(slider.value / 100));
  slider.addEventListener('change', () => slider.blur());
  Sound.onChange(refresh);
  Sound.init();
  refresh();
  return el;
}
