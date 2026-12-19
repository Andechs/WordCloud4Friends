/*
 * Spielanleitung für Startseite, Wartebereich, Großbildschirm und den Regelknopf im laufenden Spiel.
 *
 * renderRules(container, options) zeichnet die Anleitung:
 *   options.settings  Einstellungen des konkreten Spiels (dann mit echter Antwortzeit, Buzzer-Regel usw.)
 *   options.captain   true, wenn der Spieler Kapitän seines Teams ist
 *   options.compact   ohne Mini-Vorführung (für den Regel-Dialog im laufenden Spiel)
 * RulesDialog.open(options) zeigt dieselbe Anleitung als Dialog über dem Spiel.
 *
 * Die Beispielrätsel sind bewusst NICHT in puzzles-de.json enthalten, damit sie nichts verraten.
 */
'use strict';

const RULE_LEVELS = [
  { level: 1, points: 100, title: 'Alltag', text: 'Orte, Anlässe und Dinge aus dem Alltag.',
    words: ['Mehl', 'früh aufstehen', 'Ofen', 'Brezel', 'Semmel'], answer: 'Bäckerei' },
  { level: 2, points: 150, title: 'Filme, Serien & Co.', text: 'Bekannte Filme, Serien, Bücher, Figuren, Farben, Epochen.',
    words: ['Sonntagabend', 'Vorspann', 'Leiche', 'Kommissar', 'Münster'], answer: 'Tatort' },
  { level: 3, points: 200, title: 'Oberbegriffe', text: 'Kategorien, zusammengesetzte Wörter und „Kann man …“.',
    words: ['Wurzeln', 'Alarm', 'Brücke', 'Purzelbaum', 'Sahne'], answer: 'Kann man schlagen' },
  { level: 4, points: 250, title: 'Um die Ecke gedacht', text: 'Eigenschaften, an die man nicht sofort denkt: „Hat …“, „Wird …“.',
    words: ['Pistole', 'Messer', 'Koffer', 'Bratpfanne', 'Tür'], answer: 'Hat einen Griff' },
  { level: 5, points: 400, title: 'Wortspiele', text: 'Es zählt die Form, nicht die Bedeutung: Buchstaben, versteckte Wörter, Wortanfänge.',
    words: ['Marschall', 'Venusfliegenfalle', 'Neptunbrunnen', 'Merkurstab', 'Saturnring'], answer: 'Beginnt mit einem Planeten' },
];

function ruleStars(level) {
  return '★'.repeat(level) + '☆'.repeat(Math.max(0, 3 - level));
}

function renderRules(container, options = {}) {
  const s = options.settings;
  const seconds = s ? s.answerSeconds : 10;
  const minD = s ? (s.minDifficulty || 1) : 1;
  const maxD = s ? (s.maxDifficulty || 5) : 5;

  let buzzerRule = 'Jeder darf für sein Team buzzern. Der Spielleiter kann das auf den Kapitän beschränken.';
  if (s && s.buzzerMode === 'CAPTAIN_ONLY') {
    buzzerRule = options.captain
      ? '<b>In diesem Spiel darf nur der Kapitän buzzern, und das bist du!</b> Deine Mitspieler sagen dir, was sie erkannt haben.'
      : '<b>In diesem Spiel darf nur euer Kapitän (👑) buzzern.</b> Sagt ihm, was ihr erkannt habt.';
  } else if (s) {
    buzzerRule = '<b>In diesem Spiel darf jeder für sein Team buzzern.</b>';
  }
  const wrongRule = s && s.wrongAnswerRule === 'LOCK_TEAM_MINUS_POINTS'
    ? 'Falsch geraten? Dann ist dein Team für den Rest der Runde gesperrt <b>und verliert 50 Punkte</b>.'
    : 'Falsch geraten? Dann ist dein Team für den Rest der Runde gesperrt, Minuspunkte gibt es nicht.';

  const demo = options.compact ? '' : `
    <div class="rules-demo" aria-hidden="true">
      <div class="rules-demo-cloud"></div>
      <div class="rules-demo-solution"></div>
    </div>`;

  const levelInfo = s
    ? (minD === maxD ? `In diesem Spiel kommen nur Rätsel der Stufe ${minD}.` : `In diesem Spiel kommen Rätsel der Stufen ${minD} bis ${maxD}.`)
    : 'Der Spielleiter legt fest, welche Stufen vorkommen. Die Sterne zeigt jede Runde oben an.';

  container.innerHTML = `
    <div class="rules">
      <div class="rules-principle">
        <div>
          <h3>Worum geht's?</h3>
          <p>Nacheinander erscheinen Wörter in einer Wolke. <b>Alle Wörter haben eine Gemeinsamkeit.</b>
            Finde heraus, welche, und zwar schneller als die anderen Teams!</p>
          <p class="muted">Die ersten Wörter sind vage und führen oft auf eine falsche Fährte. Mit jedem neuen Wort wird es eindeutiger, aber es gibt auch weniger Punkte.</p>
        </div>
        ${demo}
      </div>

      <ol class="rules-steps">
        <li><span class="rules-icon">👀</span><div><b>Zuschauen</b><br>Lies die Wörter in der Wolke. Ältere Wörter verblassen, das neueste leuchtet.</div></li>
        <li><span class="rules-icon">🔴</span><div><b>Buzzern</b><br>Gemeinsamkeit erkannt? Drück den Buzzer auf deinem Handy (am PC geht auch die Leertaste). Die Wolke friert ein. ${buzzerRule}</div></li>
        <li><span class="rules-icon">⌨️</span><div><b>Antworten</b><br>Du hast ${seconds} Sekunden, um die Gemeinsamkeit einzutippen. Gesucht ist der <b>Oberbegriff</b>, kein weiteres Wort. Kleine Tippfehler, Groß- und Kleinschreibung und Artikel sind egal.</div></li>
        <li><span class="rules-icon">🏆</span><div><b>Punkte</b><br>Je schwerer das Rätsel und je früher du buzzerst, desto mehr Punkte. ${wrongRule} Die anderen Teams spielen weiter.</div></li>
      </ol>

      <h3>Die fünf Schwierigkeitsstufen</h3>
      <p class="muted">${levelInfo} Tipp auf ein Beispiel, um die Lösung zu sehen.</p>
      <div class="rules-levels">
        ${RULE_LEVELS.map(l => `
          <details class="rules-level ${l.level < minD || l.level > maxD ? 'inactive' : ''}">
            <summary>
              <span class="rules-level-head"><span class="rules-stars">${ruleStars(l.level)}</span>
                <b>Stufe ${l.level}: ${escapeHtml(l.title)}</b><span class="rules-points">bis ${l.points} Punkte</span></span>
              <span class="muted">${escapeHtml(l.text)}</span>
              <span class="rules-example">${l.words.map(escapeHtml).join(' · ')} …</span>
            </summary>
            <div class="rules-answer">Lösung: <b>${escapeHtml(l.answer)}</b></div>
          </details>`).join('')}
      </div>

      <h3>Teams</h3>
      <ul class="rules-list">
        <li>Ihr spielt in Teams und sammelt die Punkte gemeinsam. Wer zuerst einem Team beitritt, wird dessen <b>Kapitän</b> 👑.</li>
        <li>Der <b>Spielleiter</b> moderiert, startet die Runden und kann eine knapp daneben liegende Antwort als richtig werten.</li>
        <li>Ihr könnt alle in einem Raum vor einem Großbildschirm sitzen oder online von überall mitspielen. Die Wolke seht ihr auch auf dem Handy.</li>
      </ul>
    </div>`;

  if (!options.compact) startRulesDemo(container.querySelector('.rules-demo'));
}

/** Kleine Endlos-Vorführung des Spielprinzips mit dem Beispiel der Stufe 1. */
function startRulesDemo(el) {
  if (!el) return;
  const cloud = el.querySelector('.rules-demo-cloud');
  const solution = el.querySelector('.rules-demo-solution');
  const example = RULE_LEVELS[0];
  const spots = [[30, 22], [64, 40], [34, 62], [68, 78], [50, 44]];
  let step = 0;
  const tick = () => {
    if (!el.isConnected) return;
    if (step === 0) { cloud.innerHTML = ''; solution.textContent = ''; solution.classList.remove('show'); }
    if (step < example.words.length) {
      cloud.querySelectorAll('span').forEach(w => {
        w.classList.remove('newest');
        w.style.opacity = Math.max(0.25, Number(w.style.opacity || 1) - 0.2);
      });
      const word = document.createElement('span');
      word.className = 'newest';
      word.textContent = example.words[step];
      word.style.left = spots[step][0] + '%';
      word.style.top = spots[step][1] + '%';
      cloud.appendChild(word);
    } else if (step === example.words.length) {
      solution.innerHTML = `🔔 Buzzer! Die Gemeinsamkeit: <b>${escapeHtml(example.answer)}</b>`;
      solution.classList.add('show');
    }
    step = (step + 1) % (example.words.length + 3);
    setTimeout(tick, 1300);
  };
  tick();
}

/** Regel-Dialog über der laufenden Seite. */
const RulesDialog = {
  open(options = {}) {
    this.close();
    const backdrop = document.createElement('div');
    backdrop.className = 'rules-dialog';
    backdrop.innerHTML = `
      <div class="rules-dialog-box card" role="dialog" aria-modal="true" aria-label="Spielanleitung">
        <div class="rules-dialog-head"><h2>So wird gespielt</h2><button class="secondary rules-close" aria-label="Schließen">✕</button></div>
        <div class="rules-dialog-body"></div>
      </div>`;
    renderRules(backdrop.querySelector('.rules-dialog-body'), options);
    backdrop.addEventListener('click', e => {
      if (e.target === backdrop || e.target.closest('.rules-close')) this.close();
    });
    document.body.appendChild(backdrop);
    this.el = backdrop;
    backdrop.querySelector('.rules-close').focus();
  },
  close() {
    if (this.el) this.el.remove();
    this.el = null;
  },
  get isOpen() { return !!this.el; },
};

document.addEventListener('keydown', e => {
  if (e.key === 'Escape' && RulesDialog.isOpen) RulesDialog.close();
});

/** Kleiner „?“-Knopf, der den Regel-Dialog öffnet; getOptions liefert die aktuellen Optionen. */
function createRulesButton(getOptions) {
  const button = document.createElement('button');
  button.type = 'button';
  button.className = 'secondary rules-button';
  button.title = 'Spielanleitung';
  button.setAttribute('aria-label', 'Spielanleitung');
  button.textContent = '?';
  button.addEventListener('click', () => RulesDialog.open(getOptions ? getOptions() : {}));
  return button;
}
