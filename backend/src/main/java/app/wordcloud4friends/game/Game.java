package app.wordcloud4friends.game;

import app.wordcloud4friends.game.Round.Phase;
import app.wordcloud4friends.puzzle.Puzzle;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Ein Spiel mit seinen Spielern, Gruppen und Runden. Alle öffentlichen Methoden sind synchronisiert,
 * weil Spieler gleichzeitig über WebSockets zugreifen. Zeitabhängige Methoden bekommen die aktuelle
 * Zeit in Millisekunden übergeben, damit sie sich ohne Warten testen lassen.
 */
public final class Game {

    public static final int MAX_PLAYERS = 100;
    public static final int MAX_NAME_LENGTH = 20;
    public static final int MAX_ANSWER_LENGTH = 60;
    static final long INTRO_MS = 3_000;
    static final long RESOLVED_MS = 7_000;
    /** So lange darf ein Spieler in der Lobby weg sein (z. B. Seite neu geladen), bevor er entfernt wird. */
    static final long LOBBY_RECONNECT_MS = 30_000;

    private final String code;
    private final String hostToken = UUID.randomUUID().toString();
    private final Instant createdAt = Instant.now();
    /** Anzahl der Rätsel je Schwierigkeit (Index = Schwierigkeit). */
    private final int[] puzzlesPerDifficulty;
    private GameState state = GameState.LOBBY;
    private GameSettings settings = GameSettings.defaults();
    /** In Beitrittsreihenfolge, deshalb ist der erste Spieler einer Gruppe ihr Kapitän. */
    private final Map<String, Player> players = new LinkedHashMap<>();
    private List<Puzzle> playlist = List.of();
    private int[] scores = new int[0];
    private Round round;

    Game(String code, int[] puzzlesPerDifficulty) {
        this.code = code;
        this.puzzlesPerDifficulty = puzzlesPerDifficulty.clone();
    }

    /** Für Tests: alle Rätsel gelten als leicht. */
    Game(String code, int puzzleCount) {
        this(code, new int[] {0, puzzleCount});
    }

    /** Wie viele Rätsel es im Schwierigkeitsbereich von {@code min} bis {@code max} gibt. */
    int puzzleCount(int min, int max) {
        int sum = 0;
        for (int d = Math.max(min, 0); d <= max && d < puzzlesPerDifficulty.length; d++) {
            sum += puzzlesPerDifficulty[d];
        }
        return sum;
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

    // ------------------------------------------------------------------ Lobby

    public synchronized void updateSettings(GameSettings newSettings) {
        requireLobby();
        newSettings.validate(this::puzzleCount);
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

    /** Ein Spieler meldet sich nach Neuladen der Seite oder Verbindungsabbruch wieder an. */
    public synchronized Player rejoin(String playerId) {
        Player p = players.get(playerId);
        if (p == null) {
            throw new GameException("Dein Platz in diesem Spiel ist nicht mehr da. Bitte neu beitreten.");
        }
        p.setConnected(true, 0);
        return p;
    }

    public synchronized void disconnect(String playerId, long now) {
        Player p = players.get(playerId);
        if (p != null) {
            p.setConnected(false, now);
        }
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

    // ------------------------------------------------------------------ Spielablauf

    /** Startet das Spiel mit den ersten {@code settings.rounds()} Rätseln aus {@code shuffledPuzzles}, die im eingestellten Schwierigkeitsbereich liegen. */
    public synchronized void start(List<Puzzle> shuffledPuzzles, long now) {
        requireLobby();
        if (players.isEmpty()) {
            throw new GameException("Es ist noch niemand beigetreten.");
        }
        List<Puzzle> candidates = shuffledPuzzles.stream()
                .filter(p -> p.difficulty() >= settings.minDifficulty() && p.difficulty() <= settings.maxDifficulty())
                .toList();
        if (candidates.size() < settings.rounds()) {
            throw new GameException("Es gibt nur " + candidates.size() + " Rätsel in diesem Schwierigkeitsbereich.");
        }
        playlist = List.copyOf(candidates.subList(0, settings.rounds()));
        scores = new int[settings.teamCount()];
        state = GameState.RUNNING;
        startRound(0, now);
    }

    /**
     * Schaltet zeitgesteuert weiter: nächstes Wort, Ablauf der Antwortzeit, nächste Runde.
     *
     * @return ob sich etwas geändert hat, das die Clients sehen sollen
     */
    public synchronized boolean tick(long now) {
        if (state == GameState.LOBBY) {
            return players.values().removeIf(p -> !p.connected() && now - p.disconnectedAt() > LOBBY_RECONNECT_MS);
        }
        if (state != GameState.RUNNING) {
            return false;
        }
        Round r = round;
        switch (r.phase) {
            case INTRO -> {
                if (now >= r.phaseEndsAt) {
                    r.phase = Phase.REVEALING;
                    r.revealed = 1;
                    r.nextRevealAt = now + settings.wordIntervalMs();
                    return true;
                }
            }
            case REVEALING -> {
                if (now >= r.nextRevealAt) {
                    if (r.revealed < r.puzzle.words().size()) {
                        r.revealed++;
                        r.nextRevealAt = now + settings.wordIntervalMs();
                    } else {
                        resolveUnsolved(now);
                    }
                    return true;
                }
            }
            case BUZZED -> {
                if (now >= r.phaseEndsAt) {
                    wrongAnswer("", now);
                    return true;
                }
            }
            case RESOLVED -> {
                if (now >= r.phaseEndsAt) {
                    nextRound(now);
                    return true;
                }
            }
        }
        return false;
    }

    public synchronized void buzz(String playerId, long now) {
        requireRunning();
        Player p = player(playerId).orElseThrow(() -> new GameException("Spieler nicht gefunden."));
        if (round.phase != Phase.REVEALING) {
            throw new GameException(round.phase == Phase.BUZZED ? "Zu spät, jemand anderes war schneller!"
                    : "Gerade kann nicht gebuzzert werden.");
        }
        if (round.lockedTeams.contains(p.team())) {
            throw new GameException("Dein Team ist für diese Runde gesperrt.");
        }
        if (settings.buzzerMode() == BuzzerMode.CAPTAIN_ONLY
                && !captain(p.team()).map(c -> c.id().equals(playerId)).orElse(false)) {
            throw new GameException("In diesem Spiel darf nur der Teamkapitän buzzern.");
        }
        round.buzz = new Round.Buzz(p.id(), p.name(), p.team(), round.revealed);
        round.phase = Phase.BUZZED;
        round.phaseEndsAt = now + settings.answerSeconds() * 1000L;
    }

    public synchronized void answer(String playerId, String text, long now) {
        requireRunning();
        if (round.phase != Phase.BUZZED || !round.buzz.playerId().equals(playerId)) {
            throw new GameException("Du bist gerade nicht dran.");
        }
        String given = text == null ? "" : text.strip();
        if (given.length() > MAX_ANSWER_LENGTH) {
            given = given.substring(0, MAX_ANSWER_LENGTH);
        }
        if (AnswerChecker.isCorrect(round.puzzle, given)) {
            Round.Buzz b = round.buzz;
            award(b.name(), b.team(), b.wordsShown(), given, now);
        } else {
            wrongAnswer(given, now);
        }
    }

    /** Der Spielleiter wertet die letzte falsche Antwort doch als richtig. */
    public synchronized void acceptLastAnswer(long now) {
        requireRunning();
        Round.WrongAnswer w = round.lastWrong;
        boolean undecided = round.phase == Phase.REVEALING
                || (round.phase == Phase.RESOLVED && round.result.team() == null);
        if (w == null || !undecided) {
            throw new GameException("Es gibt keine Antwort, die nachträglich gewertet werden kann.");
        }
        scores[w.team()] += w.penalty();
        round.lastWrong = null;
        award(w.name(), w.team(), w.wordsShown(), w.text(), now);
    }

    /** Der Spielleiter beendet die Runde (oder überspringt die Lösungsanzeige). */
    public synchronized void skipRound(long now) {
        requireRunning();
        if (round.phase == Phase.RESOLVED) {
            nextRound(now);
        } else {
            resolveUnsolved(now);
        }
    }

    public synchronized void finish() {
        requireRunning();
        state = GameState.FINISHED;
    }

    private void startRound(int index, long now) {
        round = new Round(index + 1, playlist.get(index));
        round.phase = Phase.INTRO;
        round.phaseEndsAt = now + INTRO_MS;
    }

    private void nextRound(long now) {
        if (round.number < playlist.size()) {
            startRound(round.number, now);
        } else {
            state = GameState.FINISHED;
        }
    }

    private void award(String name, int team, int wordsShown, String given, long now) {
        int points = Scoring.points(round.puzzle.difficulty(), wordsShown, round.puzzle.words().size());
        scores[team] += points;
        round.result = new Round.Result(round.puzzle.answer(), name, team, points, given);
        round.buzz = null;
        round.phase = Phase.RESOLVED;
        round.phaseEndsAt = now + RESOLVED_MS;
    }

    private void wrongAnswer(String given, long now) {
        Round.Buzz b = round.buzz;
        int penalty = settings.wrongAnswerRule() == WrongAnswerRule.LOCK_TEAM_MINUS_POINTS
                ? Scoring.WRONG_ANSWER_PENALTY : 0;
        scores[b.team()] -= penalty;
        round.lockedTeams.add(b.team());
        round.lastWrong = new Round.WrongAnswer(b.playerId(), b.name(), b.team(), given, b.wordsShown(), penalty);
        round.buzz = null;
        boolean anyTeamLeft = players.values().stream().anyMatch(p -> !round.lockedTeams.contains(p.team()));
        if (anyTeamLeft) {
            round.phase = Phase.REVEALING;
            round.nextRevealAt = now + settings.wordIntervalMs();
        } else {
            resolveUnsolved(now);
        }
    }

    private void resolveUnsolved(long now) {
        round.result = new Round.Result(round.puzzle.answer(), null, null, 0, null);
        round.buzz = null;
        round.phase = Phase.RESOLVED;
        round.phaseEndsAt = now + RESOLVED_MS;
    }

    // ------------------------------------------------------------------ Ansicht

    /** Momentaufnahme für alle Teilnehmer (ohne Lösung, solange die Runde läuft). */
    public synchronized GameView view(long now) {
        List<GameView.TeamView> teams = new ArrayList<>();
        for (int t = 0; t < settings.teamCount(); t++) {
            String captainId = captain(t).map(Player::id).orElse(null);
            int team = t;
            List<GameView.PlayerView> members = players.values().stream()
                    .filter(p -> p.team() == team)
                    .map(p -> new GameView.PlayerView(p.id(), p.name(), p.id().equals(captainId), p.connected()))
                    .toList();
            int score = t < scores.length ? scores[t] : 0;
            teams.add(new GameView.TeamView(t, teamName(t), TeamNaming.TEAM_COLORS.get(t), captainId, members, score));
        }
        return new GameView(code, state, settings, teams, players.size(), MAX_PLAYERS, roundView(now));
    }

    public GameView view() {
        return view(System.currentTimeMillis());
    }

    /** Was nur der Spielleiter sieht: die Lösung der laufenden Runde. */
    public synchronized GameView.Secret secret() {
        if (round == null || state != GameState.RUNNING) {
            return null;
        }
        return new GameView.Secret(round.puzzle.answer(), round.puzzle.acceptedAnswers());
    }

    private GameView.RoundView roundView(long now) {
        if (round == null) {
            return null;
        }
        Round r = round;
        long remaining = switch (r.phase) {
            case INTRO, BUZZED, RESOLVED -> Math.max(0, r.phaseEndsAt - now);
            case REVEALING -> 0;
        };
        List<String> words = r.puzzle.words().subList(0, r.revealed);
        GameView.BuzzView buzz = r.buzz == null ? null
                : new GameView.BuzzView(r.buzz.playerId(), r.buzz.name(), r.buzz.team());
        GameView.WrongView wrong = r.lastWrong == null ? null
                : new GameView.WrongView(r.lastWrong.name(), r.lastWrong.team(), r.lastWrong.text());
        GameView.ResultView result = r.result == null ? null
                : new GameView.ResultView(r.result.solution(), r.result.playerName(), r.result.team(),
                        r.result.points(), r.result.givenAnswer());
        return new GameView.RoundView(r.puzzle.id() + "#" + r.number, r.number, playlist.size(), r.phase.name(),
                r.puzzle.difficulty(), r.puzzle.words().size(), List.copyOf(words), remaining, buzz,
                List.copyOf(r.lockedTeams), wrong, result);
    }

    // ------------------------------------------------------------------ Hilfen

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

    private void requireRunning() {
        if (state != GameState.RUNNING) {
            throw new GameException("Das Spiel läuft gerade nicht.");
        }
    }
}
