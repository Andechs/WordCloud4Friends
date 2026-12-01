/*
 * Wortwolke: neue Wörter fliegen groß und leuchtend ein, ältere werden kleiner und verblassen.
 * Die Wörter wandern durch die Wolke und drehen sich; je länger ein Wort schon zu sehen ist,
 * desto schneller. Kein Wort wird blasser als WordCloud.MIN_OPACITY.
 * Startpositionen und Richtungen sind pro Runde zufällig, aber für alle Teilnehmer gleich
 * (Seed aus dem Rundenschlüssel).
 */
'use strict';

class WordCloud {
  constructor(element) {
    this.el = element;
    this.el.classList.add('cloud');
    this.key = null;
    this.items = [];
    this.speed = 0;
    this.frozen = false;
    this.lastFrame = null;
    requestAnimationFrame(t => this.animate(t));
  }

  /** Bewegungstempo aus den Spieleinstellungen (0 = still, 10 = sehr schnell). */
  setSpeed(speed) {
    this.speed = Number(speed) || 0;
  }

  /** Bewegt alle Wörter; ältere schneller. An den Rändern prallen sie ab. */
  animate(time) {
    const dt = this.lastFrame === null ? 0 : Math.min(0.1, (time - this.lastFrame) / 1000);
    this.lastFrame = time;
    if (!this.frozen && this.speed > 0 && dt > 0) {
      const n = this.items.length;
      this.items.forEach((item, i) => {
        const age = n - 1 - i;
        const v = WordCloud.velocity(this.speed, age); // Prozent der Wolkenbreite/-höhe pro Sekunde
        item.x += item.dx * v * dt;
        item.y += item.dy * v * dt;
        if (item.x < 8 || item.x > 92) { item.dx = -item.dx; item.x = Math.min(92, Math.max(8, item.x)); }
        if (item.y < 8 || item.y > 92) { item.dy = -item.dy; item.y = Math.min(92, Math.max(8, item.y)); }
        item.spin = (item.spin + item.spinDir * WordCloud.spinRate(this.speed, age) * dt) % 360;
        item.span.style.left = item.x.toFixed(2) + '%';
        item.span.style.top = item.y.toFixed(2) + '%';
        item.span.style.setProperty('--spin', item.spin.toFixed(1) + 'deg');
      });
    }
    requestAnimationFrame(t => this.animate(t));
  }

  /** Grundtempo mal Altersfaktor: ein Wort, das schon 10 Wörter alt ist, ist viermal so schnell wie ein neues. */
  static velocity(speed, age) {
    return speed * 0.35 * (1 + age * 0.3);
  }

  /**
   * Drehung in Grad pro Sekunde: das neueste Wort dreht sich nicht, danach wird es mit jedem Wort schneller.
   * Bei Tempo 3 braucht ein 10 Wörter altes Wort etwa 5 Sekunden für eine volle Umdrehung.
   */
  static spinRate(speed, age) {
    return speed * age * 2.4;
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
    this.frozen = !!frozen;
    this.el.classList.toggle('frozen', this.frozen);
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
    const angle = this.random() * 2 * Math.PI;
    this.el.appendChild(span);
    setTimeout(() => span.classList.remove('new'), 1200);
    // Horizontal etwas langsamer, weil die Wolke breiter als hoch ist (Angaben in Prozent).
    const spinDir = this.random() < 0.5 ? -1 : 1;
    this.items.push({ span, x: pos.x, y: pos.y, dx: Math.cos(angle) * 0.6, dy: Math.sin(angle), spin: 0, spinDir });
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
      s.opacity = Math.max(WordCloud.MIN_OPACITY, 1 - age * 0.085).toFixed(2);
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

/** Untergrenze fürs Verblassen: auch das älteste Wort bleibt mit 10 % Deckkraft sichtbar. */
WordCloud.MIN_OPACITY = 0.1;
