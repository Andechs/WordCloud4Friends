/*
 * Gemeinsame Spielansicht für Spieler, Spielleiter und Großbildschirm:
 * Kopfzeile, Wortwolke mit Overlay (Ansage, Buzzer, Lösung, Endstand) und Punktestand.
 */
'use strict';

/** Sterne für die Schwierigkeit: Stufe 1–3 auf drei Plätzen, ab Stufe 4 so viele volle Sterne wie die Stufe. */
const stars = d => '★'.repeat(d) + '☆'.repeat(Math.max(0, 3 - d));

const Countdown = {
  deadline: 0,
  set(remainingMs) { this.deadline = performance.now() + remainingMs; },
  seconds() { return Math.max(0, Math.ceil((this.deadline - performance.now()) / 1000)); },
};

(function loop() {
  document.querySelectorAll('[data-countdown]').forEach(el => el.textContent = Countdown.seconds());
  requestAnimationFrame(loop);
})();

class GameScreen {
  /** container: leeres Element; options.role: PLAYER, HOST oder SCREEN */
  constructor(container, options) {
    this.role = options.role;
    container.innerHTML = `
      <div class="game">
        <div class="game-head">
          <span class="round-label"></span>
          <span class="stars"></span>
          <span class="word-count muted"></span>
        </div>
        <div class="cloud-wrap">
          <div class="cloud-el"></div>
          <div class="overlay hidden"></div>
        </div>
        <div class="banner hidden"></div>
        <div class="controls"></div>
        <div class="scores"></div>
      </div>`;
    this.root = container.querySelector('.game');
    this.cloud = new WordCloud(container.querySelector('.cloud-el'));
    this.overlay = container.querySelector('.overlay');
    this.banner = container.querySelector('.banner');
    this.controls = container.querySelector('.controls');
    this.sound = new SoundDirector();
    Sound.usePage(this.role);
    const head = this.root.querySelector('.game-head');
    head.appendChild(createSoundControl());
    if (typeof createRulesButton === 'function') {
      head.appendChild(createRulesButton(() => {
        const game = this.game;
        if (!game) return {};
        const myTeam = game.teams.find(t => t.players.some(p => p.id === this.myId));
        return { settings: game.settings, captain: !!myTeam && myTeam.captainId === this.myId, compact: true };
      }));
    }
  }

  render(game, myId) {
    this.game = game;
    this.myId = myId;
    const round = game.state === 'FINISHED' ? null : game.round;
    const team = i => game.teams[i];
    const teamLabel = i => `<span class="team-tag" style="--team:${team(i).color}">${escapeHtml(team(i).name)}</span>`;
    this.root.querySelector('.round-label').textContent = round ? `Runde ${round.number} von ${round.totalRounds}` : '';
    this.root.querySelector('.stars').textContent = round ? stars(round.difficulty) : '';
    this.root.querySelector('.word-count').textContent = round ? `${round.words.length} / ${round.totalWords} Wörter` : '';
    if (round) Countdown.set(round.remainingMs);

    this.sound.update(game);

    // Wolke
    this.cloud.setAnimation(game.settings);
    if (round) this.cloud.update(round.key, round.words, round.phase === 'BUZZED');

    // Overlay
    let overlay = '';
    if (game.state === 'FINISHED') {
      this.cloud.clear();
      const ranking = [...game.teams].filter(t => t.players.length > 0).sort((a, b) => b.score - a.score);
      overlay = `<div class="big">🏆 Endstand</div><ol class="ranking">${ranking.map(t =>
        `<li>${teamLabel(t.index)} <b>${t.score}</b> Punkte</li>`).join('')}</ol>`;
    } else if (round && round.phase === 'INTRO') {
      overlay = `<div class="muted">Gleich geht's los</div><div class="big">Runde ${round.number}</div>
        <div class="stars-big">${stars(round.difficulty)}</div>
        <div class="count" data-countdown></div>`;
    } else if (round && round.phase === 'RESOLVED') {
      const r = round.result;
      overlay = `<div class="muted">Die Gemeinsamkeit war</div><div class="big solution">${escapeHtml(r.solution)}</div>` +
        (r.team !== null
          ? `<div>${escapeHtml(r.playerName)} ${teamLabel(r.team)} hat's erkannt: <b>+${r.points}</b></div>`
          : `<div class="muted">Diesmal hat es niemand erraten.</div>`) +
        `<div class="muted small">${this.role === 'HOST' ? 'Weiter geht es mit deinem Klick unten.' : 'Warte auf den Spielleiter …'}</div>`;
    }
    this.overlay.innerHTML = overlay;
    this.overlay.classList.toggle('hidden', overlay === '');

    // Banner unter der Wolke
    let banner = '';
    if (round && round.phase === 'BUZZED') {
      const me = round.buzz.playerId === myId;
      banner = `<span class="buzz-icon">🔔</span> ${me ? '<b>Du</b> bist dran!' : `<b>${escapeHtml(round.buzz.name)}</b> ${teamLabel(round.buzz.team)} antwortet …`}
        <span class="count" data-countdown></span>`;
    } else if (round && round.phase === 'REVEALING' && round.lastWrong) {
      const w = round.lastWrong;
      banner = w.answer
        ? `❌ ${escapeHtml(w.name)} ${teamLabel(w.team)} tippte „${escapeHtml(w.answer)}“, leider falsch.`
        : `⌛ ${escapeHtml(w.name)} ${teamLabel(w.team)} hat nicht rechtzeitig geantwortet.`;
    }
    this.banner.innerHTML = banner;
    this.banner.classList.toggle('hidden', banner === '');
    this.banner.classList.toggle('buzzed', !!(round && round.phase === 'BUZZED'));

    // Punktestand
    const locked = round ? round.lockedTeams : [];
    this.root.querySelector('.scores').innerHTML = game.teams.filter(t => t.players.length > 0).map(t => `
      <div class="score ${locked.includes(t.index) ? 'locked' : ''}" style="--team:${t.color}">
        <span>${escapeHtml(t.name)}</span><b>${t.score}</b>
      </div>`).join('');
  }
}
