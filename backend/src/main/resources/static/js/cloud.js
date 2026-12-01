/*
 * Wortwolke: neue Wörter fliegen groß und leuchtend ein, ältere werden kleiner und verblassen
 * (nie unter WordCloud.MIN_OPACITY).
 *
 * Drei Animationen, einzeln auf der Spielleiterseite einstellbar:
 *  - Bewegung (0 bis 10): Wörter wandern durch die Wolke, ältere schneller, und prallen an den Rändern ab.
 *  - Rotation (-3 bis +3): 0 = keine, positiv im Uhrzeigersinn, negativ dagegen; ältere drehen sich schneller.
 *  - Vibration (0 bis 3): 0 = keine, 1 = leichtes Zittern, 2 = leichtes Pulsieren,
 *    3 = Zittern, das mit dem Alter des Wortes stärker wird.
 * Beim Buzzern steht alles still.
 *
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
    this.motion = 0;
    this.rotation = 0;
    this.vibration = 0;
    this.frozen = false;
    this.lastFrame = null;
    this.lastJitter = 0;
    requestAnimationFrame(t => this.animate(t));
  }

  /** Übernimmt die Animations-Einstellungen aus den Spieleinstellungen. */
  setAnimation(settings) {
    this.motion = Number(settings.motionSpeed) || 0;
    this.rotation = Number(settings.rotation) || 0;
    const vibration = Number(settings.vibration) || 0;
    if (vibration !== this.vibration) {
      this.vibration = vibration;
      this.items.forEach(item => WordCloud.resetVibration(item.span));
    }
  }

  animate(time) {
    const dt = this.lastFrame === null ? 0 : Math.min(0.1, (time - this.lastFrame) / 1000);
    this.lastFrame = time;
    if (!this.frozen && dt > 0) {
      const n = this.items.length;
      const jitterNow = time - this.lastJitter > 50; // Zittern ca. 20-mal pro Sekunde, sonst wirkt es verwischt
      if (jitterNow) this.lastJitter = time;
      this.items.forEach((item, i) => {
        const age = n - 1 - i;
        const style = item.span.style;
        if (this.motion > 0) {
          const v = WordCloud.velocity(this.motion, age); // Prozent der Wolkenbreite/-höhe pro Sekunde
          item.x += item.dx * v * dt;
          item.y += item.dy * v * dt;
          if (item.x < 8 || item.x > 92) { item.dx = -item.dx; item.x = Math.min(92, Math.max(8, item.x)); }
          if (item.y < 8 || item.y > 92) { item.dy = -item.dy; item.y = Math.min(92, Math.max(8, item.y)); }
          style.left = item.x.toFixed(2) + '%';
          style.top = item.y.toFixed(2) + '%';
        }
        if (this.rotation !== 0) {
          item.spin = (item.spin + WordCloud.spinRate(this.rotation, age) * dt) % 360;
          style.setProperty('--spin', item.spin.toFixed(1) + 'deg');
        }
        if (this.vibration === 2) {
          const scale = 1 + 0.07 * Math.sin(2 * Math.PI * time / 1600 + item.phase);
          style.setProperty('--pulse', scale.toFixed(3));
        } else if ((this.vibration === 1 || this.vibration === 3) && jitterNow) {
          const amplitude = WordCloud.jitterAmplitude(this.vibration, age);
          style.setProperty('--jx', ((Math.random() * 2 - 1) * amplitude).toFixed(1) + 'px');
          style.setProperty('--jy', ((Math.random() * 2 - 1) * amplitude).toFixed(1) + 'px');
        }
      });
    }
    requestAnimationFrame(t => this.animate(t));
  }

  /** Bewegung: ein Wort, das schon 10 Wörter alt ist, ist viermal so schnell wie ein neues. */
  static velocity(motion, age) {
    return motion * 0.35 * (1 + age * 0.3);
  }

  /**
   * Drehung in Grad pro Sekunde (Vorzeichen = Richtung): das neueste Wort dreht sich nicht, danach mit jedem
   * Wort schneller. Bei Rotation 3 braucht ein 10 Wörter altes Wort etwa 5 Sekunden für eine Umdrehung.
   */
  static spinRate(rotation, age) {
    return rotation * age * 2.4;
  }

  /** Zitter-Ausschlag in Pixeln: Stufe 1 gleichmäßig leicht, Stufe 3 wächst mit dem Alter. */
  static jitterAmplitude(vibration, age) {
    return vibration === 3 ? Math.min(12, 0.4 + age * 0.6) : 1.5;
  }

  static resetVibration(span) {
    span.style.removeProperty('--jx');
    span.style.removeProperty('--jy');
    span.style.removeProperty('--pulse');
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
    const phase = this.random() * 2 * Math.PI;
    this.items.push({ span, x: pos.x, y: pos.y, dx: Math.cos(angle) * 0.6, dy: Math.sin(angle), spin: 0, phase });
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
