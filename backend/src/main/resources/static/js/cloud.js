/*
 * Wortwolke: neue Wörter fliegen groß und leuchtend ein, ältere werden kleiner und verblassen.
 * Positionen sind pro Runde zufällig, aber für alle Teilnehmer gleich (Seed aus dem Rundenschlüssel).
 */
'use strict';

class WordCloud {
  constructor(element) {
    this.el = element;
    this.el.classList.add('cloud');
    this.key = null;
    this.items = [];
  }

  /** words: bisher eingeblendete Wörter (ältestes zuerst); frozen: nach einem Buzzer eingefroren. */
  update(key, words, frozen) {
    if (key !== this.key) {
      this.key = key;
      this.items = [];
      this.el.innerHTML = '';
      this.random = WordCloud.seededRandom(key || '');
    }
    for (let i = this.items.length; i < words.length; i++) {
      this.add(words[i]);
    }
    this.restyle();
    this.el.classList.toggle('frozen', !!frozen);
  }

  clear() {
    this.key = null;
    this.items = [];
    this.el.innerHTML = '';
  }

  add(text) {
    const pos = this.findSpot();
    const span = document.createElement('span');
    span.className = 'word new';
    span.textContent = text;
    span.style.left = pos.x + '%';
    span.style.top = pos.y + '%';
    span.style.setProperty('--tilt', ((this.random() - 0.5) * 10).toFixed(1) + 'deg');
    span.style.setProperty('--drift', (6 + this.random() * 6).toFixed(1) + 's');
    span.style.setProperty('--delay', (-this.random() * 6).toFixed(1) + 's');
    this.el.appendChild(span);
    setTimeout(() => span.classList.remove('new'), 1200);
    this.items.push({ span, x: pos.x, y: pos.y });
  }

  /** Sucht unter mehreren zufälligen Kandidaten die Stelle mit dem größten Abstand zu den jüngsten Wörtern. */
  findSpot() {
    if (this.items.length === 0) {
      return { x: 50, y: 50 };
    }
    const recent = this.items.slice(-10);
    let best = null;
    let bestScore = -1;
    for (let i = 0; i < 40; i++) {
      const x = 14 + this.random() * 72;
      const y = 12 + this.random() * 76;
      let min = Infinity;
      recent.forEach((item, idx) => {
        const weight = 0.6 + 0.4 * (idx + 1) / recent.length; // jüngere Wörter zählen mehr
        const d = Math.hypot((x - item.x) * 0.55, y - item.y) / weight;
        min = Math.min(min, d);
      });
      if (min > bestScore) {
        bestScore = min;
        best = { x, y };
      }
    }
    return best;
  }

  restyle() {
    const n = this.items.length;
    this.items.forEach((item, i) => {
      const age = n - 1 - i;
      const s = item.span.style;
      s.opacity = Math.max(0.1, 1 - age * 0.085).toFixed(2);
      s.fontSize = Math.max(0.85, 2.6 - age * 0.16).toFixed(2) + 'em';
      s.zIndex = String(100 - age);
      item.span.classList.toggle('newest', age === 0);
    });
  }

  static seededRandom(seedText) {
    let h = 1779033703 ^ seedText.length;
    for (let i = 0; i < seedText.length; i++) {
      h = Math.imul(h ^ seedText.charCodeAt(i), 3432918353);
      h = (h << 13) | (h >>> 19);
    }
    let a = h >>> 0;
    return () => { // mulberry32
      a = (a + 0x6D2B79F5) | 0;
      let t = Math.imul(a ^ (a >>> 15), 1 | a);
      t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }
}
