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
 * <p>Client an Server: {@code host} (code, token), {@code join} (code, name, team), {@code screen} (code),
 * {@code settings} (settings, nur Spielleiter), {@code switchTeam} (team).
 *
 * <p>Server an Client: {@code welcome} (role, playerId), {@code state} (game), {@code error} (message).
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
                case "screen" -> onScreen(session, msg);
                case "settings" -> onSettings(session, msg);
                case "switchTeam" -> onSwitchTeam(session, msg);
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
                game.leave(c.playerId());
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
        send(session, Map.of("type", "welcome", "role", role.name(), "playerId", playerId == null ? "" : playerId));
        broadcast(game);
    }

    private Connection connection(WebSocketSession session) {
        Connection c = connections.get(session.getId());
        if (c == null) {
            throw new GameException("Bitte zuerst einem Spiel beitreten.");
        }
        return c;
    }

    void broadcast(Game game) {
        Map<String, Object> state = Map.of("type", "state", "game", game.view());
        connections.values().stream()
                .filter(c -> c.code().equals(game.code()))
                .forEach(c -> send(c.session(), state));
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
