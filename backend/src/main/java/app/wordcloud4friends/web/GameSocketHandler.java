package app.wordcloud4friends.web;

import app.wordcloud4friends.game.Game;
import app.wordcloud4friends.game.GameException;
import app.wordcloud4friends.game.GameService;
import app.wordcloud4friends.game.GameSettings;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Echtzeit-Kanal für Spielleiter, Spieler und Großbildschirm. Nachrichten sind JSON-Objekte mit einem Feld
 * {@code type}. Nach jeder Änderung bekommen alle Teilnehmer eines Spiels den neuen Stand ({@code state}).
 *
 * <p>Client an Server: {@code host} (code, token), {@code join} (code, name, team), {@code rejoin} (code, playerId),
 * {@code screen} (code), {@code switchTeam} (team), {@code buzz}, {@code answer} (text). Nur Spielleiter:
 * {@code settings} (settings), {@code start}, {@code accept}, {@code skip}, {@code end}, {@code cancel}.
 *
 * <p>Server an Client: {@code welcome} (role, playerId, name), {@code state} (game, beim Spielleiter zusätzlich
 * secret mit der Lösung), {@code cancelled} (der Spielleiter hat das Spiel abgebrochen, es gibt es nicht mehr),
 * {@code error} (message).
 */
@Component
public class GameSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(GameSocketHandler.class);

    private final GameService games;
    private final ObjectMapper mapper;
    private final Map<String, Connection> connections = new ConcurrentHashMap<>();

    public GameSocketHandler(GameService games, ObjectMapper mapper) {
        this.games = games;
        this.mapper = mapper;
    }

    enum Role { HOST, PLAYER, SCREEN }

    record Connection(WebSocketSession session, String code, Role role, String playerId) {
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        try {
            JsonNode msg = mapper.readTree(message.getPayload());
            String type = msg.path("type").asText();
            switch (type) {
                case "host" -> onHost(session, msg);
                case "join" -> onJoin(session, msg);
                case "rejoin" -> onRejoin(session, msg);
                case "screen" -> onScreen(session, msg);
                case "settings" -> onSettings(session, msg);
                case "switchTeam" -> onSwitchTeam(session, msg);
                case "buzz" -> playerAction(session, (game, id, now) -> game.buzz(id, now));
                case "answer" -> playerAction(session, (game, id, now) -> game.answer(id, msg.path("text").asText(), now));
                case "start" -> hostAction(session, (game, now) -> games.start(game, now));
                case "accept" -> hostAction(session, (game, now) -> game.acceptLastAnswer(now));
                case "skip" -> hostAction(session, (game, now) -> game.skipRound(now));
                case "end" -> hostAction(session, (game, now) -> game.finish(now));
                case "cancel" -> onCancel(session);
                default -> throw new GameException("Unbekannte Nachricht: " + type);
            }
        } catch (GameException e) {
            send(session, Map.of("type", "error", "message", e.getMessage()));
        } catch (IOException | IllegalArgumentException e) {
            log.debug("Ungültige Nachricht", e);
            send(session, Map.of("type", "error", "message", "Ungültige Nachricht."));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Connection c = connections.remove(session.getId());
        if (c != null && c.role() == Role.PLAYER) {
            games.find(c.code()).ifPresent(game -> {
                game.disconnect(c.playerId(), System.currentTimeMillis());
                broadcast(game);
            });
        }
    }

    private void onHost(WebSocketSession session, JsonNode msg) {
        Game game = games.get(msg.path("code").asText());
        if (!game.isHost(msg.path("token").asText())) {
            throw new GameException("Du bist nicht der Spielleiter dieses Spiels.");
        }
        register(session, game, Role.HOST, null);
    }

    private void onJoin(WebSocketSession session, JsonNode msg) {
        requireUnregistered(session);
        Game game = games.get(msg.path("code").asText());
        Integer team = msg.hasNonNull("team") ? msg.get("team").asInt() : null;
        var player = game.join(msg.path("name").asText(), team);
        register(session, game, Role.PLAYER, player.id());
    }

    private void onRejoin(WebSocketSession session, JsonNode msg) {
        requireUnregistered(session);
        Game game = games.get(msg.path("code").asText());
        var player = game.rejoin(msg.path("playerId").asText());
        register(session, game, Role.PLAYER, player.id());
    }

    interface PlayerAction {
        void run(Game game, String playerId, long now);
    }

    interface HostAction {
        void run(Game game, long now);
    }

    private void playerAction(WebSocketSession session, PlayerAction action) {
        Connection c = connection(session);
        if (c.role() != Role.PLAYER) {
            throw new GameException("Das dürfen nur Spieler.");
        }
        Game game = games.get(c.code());
        action.run(game, c.playerId(), System.currentTimeMillis());
        broadcast(game);
    }

    private void hostAction(WebSocketSession session, HostAction action) {
        Connection c = connection(session);
        if (c.role() != Role.HOST) {
            throw new GameException("Das darf nur der Spielleiter.");
        }
        Game game = games.get(c.code());
        action.run(game, System.currentTimeMillis());
        broadcast(game);
    }

    /** Der Spielleiter bricht das Spiel ab: alle Teilnehmer erfahren es, danach gibt es das Spiel nicht mehr. */
    private void onCancel(WebSocketSession session) {
        Connection c = connection(session);
        if (c.role() != Role.HOST) {
            throw new GameException("Das darf nur der Spielleiter.");
        }
        Game game = games.get(c.code());
        games.cancel(game, System.currentTimeMillis());
        Map<String, Object> cancelled = Map.of("type", "cancelled",
                "message", "Der Spielleiter hat das Spiel abgebrochen.");
        connections.values().removeIf(other -> {
            if (!other.code().equals(game.code())) {
                return false;
            }
            send(other.session(), cancelled);
            try {
                other.session().close(CloseStatus.NORMAL);
            } catch (IOException | IllegalStateException e) {
                log.debug("Schließen von {} fehlgeschlagen", other.session().getId(), e);
            }
            return true;
        });
    }

    private void onScreen(WebSocketSession session, JsonNode msg) {
        register(session, games.get(msg.path("code").asText()), Role.SCREEN, null);
    }

    private void onSettings(WebSocketSession session, JsonNode msg) throws IOException {
        Connection c = connection(session);
        if (c.role() != Role.HOST) {
            throw new GameException("Nur der Spielleiter darf Einstellungen ändern.");
        }
        Game game = games.get(c.code());
        game.updateSettings(mapper.treeToValue(msg.path("settings"), GameSettings.class));
        broadcast(game);
    }

    private void onSwitchTeam(WebSocketSession session, JsonNode msg) {
        Connection c = connection(session);
        if (c.role() != Role.PLAYER) {
            throw new GameException("Nur Spieler können die Gruppe wechseln.");
        }
        Game game = games.get(c.code());
        game.switchTeam(c.playerId(), msg.path("team").asInt());
        broadcast(game);
    }

    private void requireUnregistered(WebSocketSession session) {
        if (connections.containsKey(session.getId())) {
            throw new GameException("Diese Verbindung ist schon angemeldet.");
        }
    }

    private void register(WebSocketSession raw, Game game, Role role, String playerId) {
        requireUnregistered(raw);
        var session = new ConcurrentWebSocketSessionDecorator(raw, 5_000, 512 * 1024);
        connections.put(raw.getId(), new Connection(session, game.code(), role, playerId));
        String name = playerId == null ? "" : game.player(playerId).map(p -> p.name()).orElse("");
        send(session, Map.of("type", "welcome", "role", role.name(), "playerId", playerId == null ? "" : playerId,
                "name", name, "code", game.code()));
        broadcast(game);
    }

    private Connection connection(WebSocketSession session) {
        Connection c = connections.get(session.getId());
        if (c == null) {
            throw new GameException("Bitte zuerst einem Spiel beitreten.");
        }
        return c;
    }

    /** Schickt allen Teilnehmern eines Spiels den aktuellen Stand; der Spielleiter bekommt die Lösung dazu. */
    public void broadcast(Game game) {
        Map<String, Object> state = Map.of("type", "state", "game", game.view());
        var secret = game.secret();
        Map<String, Object> hostState = secret == null ? state
                : Map.of("type", "state", "game", state.get("game"), "secret", secret);
        connections.values().stream()
                .filter(c -> c.code().equals(game.code()))
                .forEach(c -> send(c.session(), c.role() == Role.HOST ? hostState : state));
    }

    private void send(WebSocketSession session, Object payload) {
        if (!session.isOpen()) {
            return;
        }
        try {
            session.sendMessage(new TextMessage(mapper.writeValueAsString(payload)));
        } catch (IOException | IllegalStateException e) {
            log.debug("Senden an {} fehlgeschlagen", session.getId(), e);
        }
    }
}
