package app.wordcloud4friends.game;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Ein Spiel mit seinen Spielern und Gruppen. Alle öffentlichen Methoden sind synchronisiert,
 * weil Spieler gleichzeitig über WebSockets zugreifen.
 */
public final class Game {

    public static final int MAX_PLAYERS = 100;
    public static final int MAX_NAME_LENGTH = 20;

    private final String code;
    private final String hostToken = UUID.randomUUID().toString();
    private final Instant createdAt = Instant.now();
    private final int puzzleCount;
    private GameState state = GameState.LOBBY;
    private GameSettings settings = GameSettings.defaults();
    /** In Beitrittsreihenfolge, deshalb ist der erste Spieler einer Gruppe ihr Kapitän. */
    private final Map<String, Player> players = new LinkedHashMap<>();

    Game(String code, int puzzleCount) {
        this.code = code;
        this.puzzleCount = puzzleCount;
    }

    public String code() {
        return code;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public boolean isHost(String token) {
        return hostToken.equals(token);
    }

    String hostToken() {
        return hostToken;
    }

    public synchronized GameState state() {
        return state;
    }

    public synchronized GameSettings settings() {
        return settings;
    }

    public synchronized void updateSettings(GameSettings newSettings) {
        requireLobby();
        newSettings.validate(puzzleCount);
        for (Player p : players.values()) {
            if (p.team() >= newSettings.teamCount()) {
                throw new GameException("Gruppe " + (p.team() + 1) + " hat noch Spieler. "
                        + "Weniger Gruppen gehen erst, wenn sie leer ist.");
            }
        }
        this.settings = newSettings;
    }

    /**
     * Fügt einen Spieler hinzu.
     *
     * @param team gewünschte Gruppe oder {@code null} für die kleinste Gruppe
     */
    public synchronized Player join(String rawName, Integer team) {
        requireLobby();
        String name = rawName == null ? "" : rawName.strip();
        if (name.isEmpty()) {
            throw new GameException("Bitte gib dir einen Namen.");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new GameException("Der Name darf höchstens " + MAX_NAME_LENGTH + " Zeichen lang sein.");
        }
        if (players.size() >= MAX_PLAYERS) {
            throw new GameException("Das Spiel ist voll (" + MAX_PLAYERS + " Spieler).");
        }
        if (players.values().stream().anyMatch(p -> p.name().equalsIgnoreCase(name))) {
            throw new GameException("Der Name „" + name + "“ ist schon vergeben.");
        }
        Player player = new Player(name, team == null ? smallestTeam() : checkedTeam(team));
        players.put(player.id(), player);
        return player;
    }

    public synchronized void switchTeam(String playerId, int team) {
        requireLobby();
        player(playerId).orElseThrow(() -> new GameException("Spieler nicht gefunden.")).moveTo(checkedTeam(team));
    }

    public synchronized void leave(String playerId) {
        players.remove(playerId);
    }

    public synchronized Optional<Player> player(String playerId) {
        return Optional.ofNullable(players.get(playerId));
    }

    public synchronized int playerCount() {
        return players.size();
    }

    /** Der Kapitän einer Gruppe ist ihr am längsten anwesendes Mitglied. */
    public synchronized Optional<Player> captain(int team) {
        return players.values().stream().filter(p -> p.team() == team).findFirst();
    }

    public synchronized String teamName(int team) {
        return settings.teamNaming().teamName(team, captain(team).map(Player::name).orElse(null));
    }

    /** Momentaufnahme für die Clients. */
    public synchronized GameView view() {
        List<GameView.TeamView> teams = new ArrayList<>();
        for (int t = 0; t < settings.teamCount(); t++) {
            String captainId = captain(t).map(Player::id).orElse(null);
            int team = t;
            List<GameView.PlayerView> members = players.values().stream()
                    .filter(p -> p.team() == team)
                    .map(p -> new GameView.PlayerView(p.id(), p.name(), p.id().equals(captainId)))
                    .toList();
            teams.add(new GameView.TeamView(t, teamName(t), TeamNaming.TEAM_COLORS.get(t), captainId, members));
        }
        return new GameView(code, state, settings, teams, players.size(), MAX_PLAYERS);
    }

    private int smallestTeam() {
        int best = 0;
        long bestSize = Long.MAX_VALUE;
        for (int t = 0; t < settings.teamCount(); t++) {
            int team = t;
            long size = players.values().stream().filter(p -> p.team() == team).count();
            if (size < bestSize) {
                best = t;
                bestSize = size;
            }
        }
        return best;
    }

    private int checkedTeam(int team) {
        if (team < 0 || team >= settings.teamCount()) {
            throw new GameException("Diese Gruppe gibt es nicht.");
        }
        return team;
    }

    private void requireLobby() {
        if (state != GameState.LOBBY) {
            throw new GameException("Das Spiel läuft schon.");
        }
    }
}
