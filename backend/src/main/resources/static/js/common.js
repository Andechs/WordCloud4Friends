/* Gemeinsame Helfer für alle Seiten. */
'use strict';

function escapeHtml(text) {
  return String(text).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

function showError(message) {
  let toast = document.querySelector('.toast');
  if (!toast) {
    toast = document.createElement('div');
    toast.className = 'toast';
    document.body.appendChild(toast);
  }
  toast.textContent = message;
  toast.classList.add('show');
  clearTimeout(showError.timer);
  showError.timer = setTimeout(() => toast.classList.remove('show'), 4000);
}

/**
 * Öffnet die WebSocket-Verbindung und meldet sich mit hello an (Objekt oder Funktion, die eins liefert).
 * Bricht die Verbindung ab, wird automatisch neu verbunden; hello kann über api.hello angepasst werden.
 */
function connectGame(hello, onMessage) {
  const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:';
  const api = { hello, socket: null };
  api.send = msg => {
    if (api.socket && api.socket.readyState === WebSocket.OPEN) api.socket.send(JSON.stringify(msg));
    else showError('Keine Verbindung zum Server.');
  };
  api.close = () => { api.stopped = true; if (api.socket) api.socket.close(); };
  function open() {
    const socket = new WebSocket(`${protocol}//${location.host}/ws`);
    api.socket = socket;
    socket.addEventListener('open', () => {
      const msg = typeof api.hello === 'function' ? api.hello() : api.hello;
      socket.send(JSON.stringify(msg));
    });
    socket.addEventListener('message', e => {
      const msg = JSON.parse(e.data);
      if (msg.type === 'error') showError(msg.message);
      onMessage(msg);
    });
    socket.addEventListener('close', () => {
      if (api.stopped) return;
      showError('Verbindung unterbrochen, verbinde neu …');
      setTimeout(open, 2000);
    });
  }
  open();
  return api;
}

/** Zeichnet die Gruppen mit Mitgliedern; renderExtra(team) kann HTML unter jede Gruppe hängen. */
function renderTeams(container, game, myPlayerId, renderExtra) {
  container.innerHTML = game.teams.map(team => `
    <div class="team" style="--team:${team.color}">
      <h3>${escapeHtml(team.name)} <span class="muted">(${team.players.length})</span></h3>
      <ul>${team.players.length === 0 ? '<li class="empty">noch leer</li>' : team.players.map(p =>
        `<li class="${p.captain ? 'captain' : ''} ${p.id === myPlayerId ? 'me' : ''} ${p.connected ? '' : 'offline'}">${escapeHtml(p.name)}</li>`).join('')}</ul>
      ${renderExtra ? renderExtra(team) : ''}
    </div>`).join('');
}

function param(name) {
  return new URLSearchParams(location.search).get(name);
}
