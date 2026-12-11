package app.wordcloud4friends.game;

import app.wordcloud4friends.game.Round.Phase;
import app.wordcloud4friends.puzzle.Puzzle;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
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
    /** So lange darf ein Spieler in der Lobby weg sein (z. B. Seite neu geladen), bevor er entfernt wird. */
    static final long LOBBY_RECONNECT_MS = 30_000;
    /** Bei automatischer Zuteilung entsteht ein neues Team erst, wenn alle Teams so viele Spieler haben. */
    static final int AUTO_TEAM_SIZE = 2;

    private final String code;
    /** Eindeutig, auch wenn ein Code später wieder vergeben wird. */
    private final String id = UUID.randomUUID().toString();
    private final String hostToken = UUID.randomUUID().toString();
    private final Instant createdAt = Instant.now();
    /** Anzahl der Rätsel je Schwierigkeit (Index = Schwierigkeit). */
    private final int[] puzzlesPerDifficulty;
    private GameState state = GameState.LOBBY;
    private GameSettings settings = GameSettings.defaults();
    private final Random random;
    /** Aktuelle Anzahl der Teams, zwischen Minimum und Maximum der Einstellungen. */
    private int teamCount = settings.minTeams();
    /** Zufällige Reihenfolge der Namen des Schemas: Team t heißt wie der Name an Stelle nameOrder[t]. */
    private List<Integer> nameOrder;
    /** In Beitrittsreihenfolge, deshalb ist der erste Spieler einer Gruppe ihr Kapitän. */
    private final Map<String, Player> players = new LinkedHashMap<>();
    private List<Puzzle> playlist = List.of();
    private int[] scores = new int[0];
    private Round round;
    private GameEventListener events = GameEventListener.NONE;
    private long startedAt;

    Game(String code, int[] puzzlesPerDifficulty, Random random) {
        this.code = code;
        this.puzzlesPerDifficulty = puzzlesPerDifficulty.clone();
        this.random = random;
        this.nameOrder = new ArrayList<>(settings.teamNaming().randomOrder(random));
    }

    Game(String code, int[] puzzlesPerDifficulty) {
        this(code, puzzlesPerDifficulty, new Random());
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

    public String id() {
        return id;
    }

    /** Empfänger für Spielereignisse, z. B. das Spielprotokoll. */
    public synchronized void setEventListener(GameEventListener listener) {
        this.events = listener == null ? GameEventListener.NONE : listener;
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
        int highestUsed = players.values().stream().mapToInt(Player::team).max().orElse(-1);
        if (highestUsed >= newSettings.maxTeams()) {
            throw new GameException("„" + teamName(highestUsed) + "“ hat noch Spieler. "
                    + "Weniger Teams gehen erst, wenn es leer ist.");
        }
        // Neues Minimum: so viele Teams wie verlangt, aber keine mit Spielern verlieren; sonst bleibt es, wie es ist.
        int count = newSettings.minTeams() != settings.minTeams()
                ? Math.max(newSettings.minTeams(), highestUsed + 1)
                : Math.max(newSettings.minTeams(), Math.min(teamCount, newSettings.maxTeams()));
        if (newSettings.teamNaming() != settings.teamNaming()) {
            nameOrder = new ArrayList<>(newSettings.teamNaming().randomOrder(random));
        }
        this.teamCount = Math.max(count, highestUsed + 1);
        this.settings = newSettings;
    }

    public synchronized int teamCount() {
        return teamCount;
    }

    /**
     * Fügt einen Spieler hinzu.
     *
     * @param team gewünschte Gruppe ({@link #teamCount()} gründet ein neues Team) oder {@code null} für die
     *     kleinste Gruppe; bei automatischer Zuteilung zählt der Wunsch nicht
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
        boolean auto = settings.teamAssignment() == TeamAssignment.AUTO;
        Player player = new Player(name, auto || team == null ? autoTeam(auto) : chosenTeam(team));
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
        if (settings.teamAssignment() == TeamAssignment.AUTO) {
            throw new GameException("Die Teams werden in diesem Spiel automatisch zugeteilt.");
        }
        Player p = player(playerId).orElseThrow(() -> new GameException("Spieler nicht gefunden."));
        if (team != p.team()) {
            p.moveTo(chosenTeam(team));
        }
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
        return settings.teamNaming().teamName(team, nameOrder.get(team), captain(team).map(Player::name).orElse(null));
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
        prepareTeams();
        playlist = List.copyOf(candidates.subList(0, settings.rounds()));
        scores = new int[teamCount];
        state = GameState.RUNNING;
        startedAt = now;
        logGameStarted();
        startRound(0, now);
    }

    /**
     * Schaltet zeitgesteuert weiter: nächstes Wort, Ablauf der Antwortzeit.
     * Die Lösungsanzeige (RESOLVED) bleibt stehen, bis der Spielleiter die nächste Runde startet.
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
                        resolveUnsolved("all_words_shown");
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
                // wartet auf den Spielleiter (skipRound)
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
        emit("buzz", "round", round.number, "player", p.name(), "team", teamName(p.team()), "teamIndex", p.team(),
                "wordsShown", round.revealed);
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
            award(b.name(), b.team(), b.wordsShown(), given, "correct_answer");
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
        award(w.name(), w.team(), w.wordsShown(), w.text(), "accepted_by_host");
    }

    /** Der Spielleiter beendet die Runde (oder überspringt die Lösungsanzeige). */
    public synchronized void skipRound(long now) {
        requireRunning();
        if (round.phase == Phase.RESOLVED) {
            nextRound(now);
        } else {
            resolveUnsolved("skipped_by_host");
        }
    }

    public synchronized void finish(long now) {
        requireRunning();
        state = GameState.FINISHED;
        logGameFinished("ended_by_host", now);
    }

    /** Das Spiel wird aufgeräumt, ohne dass es zu Ende gespielt wurde. */
    public synchronized void abandon(long now) {
        if (state == GameState.RUNNING) {
            logGameFinished("abandoned", now);
        }
    }

    private void startRound(int index, long now) {
        round = new Round(index + 1, playlist.get(index));
        round.phase = Phase.INTRO;
        round.phaseEndsAt = now + INTRO_MS;
        emit("round_started", "round", round.number, "of", playlist.size(), "puzzleId", round.puzzle.id(),
                "solution", round.puzzle.answer(), "difficulty", round.puzzle.difficulty(),
                "words", round.puzzle.words().size(), "connectedPlayers",
                players.values().stream().filter(Player::connected).count());
    }

    private void nextRound(long now) {
        if (round.number < playlist.size()) {
            startRound(round.number, now);
        } else {
            state = GameState.FINISHED;
            logGameFinished("completed", now);
        }
    }

    private void award(String name, int team, int wordsShown, String given, String outcome) {
        int points = Scoring.points(round.puzzle.difficulty(), wordsShown, round.puzzle.words().size());
        scores[team] += points;
        round.result = new Round.Result(round.puzzle.answer(), name, team, points, given);
        round.buzz = null;
        round.phase = Phase.RESOLVED;
        emit("round_ended", "round", round.number, "puzzleId", round.puzzle.id(), "solution", round.puzzle.answer(),
                "difficulty", round.puzzle.difficulty(), "outcome", outcome, "player", name, "team", teamName(team),
                "teamIndex", team, "answer", given, "points", points, "wordsShown", wordsShown,
                "words", round.puzzle.words().size(), "scores", scoreMap());
    }

    private void wrongAnswer(String given, long now) {
        Round.Buzz b = round.buzz;
        int penalty = settings.wrongAnswerRule() == WrongAnswerRule.LOCK_TEAM_MINUS_POINTS
                ? Scoring.WRONG_ANSWER_PENALTY : 0;
        scores[b.team()] -= penalty;
        round.lockedTeams.add(b.team());
        round.lastWrong = new Round.WrongAnswer(b.playerId(), b.name(), b.team(), given, b.wordsShown(), penalty);
        round.buzz = null;
        emit("wrong_answer", "round", round.number, "player", b.name(), "team", teamName(b.team()),
                "teamIndex", b.team(), "answer", given, "timeout", given.isEmpty() && now >= round.phaseEndsAt,
                "wordsShown", b.wordsShown(), "penalty", penalty);
        boolean anyTeamLeft = players.values().stream().anyMatch(p -> !round.lockedTeams.contains(p.team()));
        if (anyTeamLeft) {
            round.phase = Phase.REVEALING;
            round.nextRevealAt = now + settings.wordIntervalMs();
        } else {
            resolveUnsolved("all_teams_locked");
        }
    }

    private void resolveUnsolved(String outcome) {
        round.result = new Round.Result(round.puzzle.answer(), null, null, 0, null);
        round.buzz = null;
        round.phase = Phase.RESOLVED;
        emit("round_ended", "round", round.number, "puzzleId", round.puzzle.id(), "solution", round.puzzle.answer(),
                "difficulty", round.puzzle.difficulty(), "outcome", outcome, "points", 0, "wordsShown", round.revealed,
                "words", round.puzzle.words().size(), "lockedTeams",
                round.lockedTeams.stream().sorted().map(this::teamName).toList(), "scores", scoreMap());
    }

    // ------------------------------------------------------------------ Protokoll

    private void emit(String event, Object... keyValues) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            data.put((String) keyValues[i], keyValues[i + 1]);
        }
        try {
            events.onEvent(this, event, data);
        } catch (RuntimeException e) {
            // Das Protokoll darf das Spiel nie stören.
        }
    }

    private void logGameStarted() {
        List<Map<String, Object>> teams = new ArrayList<>();
        for (int t = 0; t < teamCount; t++) {
            int team = t;
            String captainName = captain(t).map(Player::name).orElse(null);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("index", t);
            m.put("name", teamName(t));
            m.put("captain", captainName);
            m.put("players", players.values().stream().filter(p -> p.team() == team).map(Player::name).toList());
            teams.add(m);
        }
        emit("game_started", "createdAt", createdAt.toString(), "settings", settings, "playerCount", players.size(),
                "teamCount", teamCount, "teams", teams, "puzzles",
                playlist.stream().map(p -> Map.of("id", p.id(), "solution", p.answer(), "difficulty", p.difficulty()))
                        .toList());
    }

    private void logGameFinished(String reason, long now) {
        List<Map<String, Object>> ranking = new ArrayList<>();
        for (int t = 0; t < scores.length; t++) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("team", teamName(t));
            m.put("teamIndex", t);
            m.put("score", scores[t]);
            ranking.add(m);
        }
        ranking.sort((a, b) -> Integer.compare((int) b.get("score"), (int) a.get("score")));
        int best = ranking.isEmpty() ? 0 : (int) ranking.get(0).get("score");
        List<Object> winners = ranking.stream().filter(m -> (int) m.get("score") == best).map(m -> m.get("team")).toList();
        emit("game_finished", "reason", reason, "roundsPlayed", round == null ? 0
                : (round.phase == Phase.RESOLVED ? round.number : round.number - 1), "roundsPlanned", playlist.size(),
                "durationSeconds", Math.max(0, (now - startedAt) / 1000), "ranking", ranking, "winners", winners);
    }

    private Map<String, Integer> scoreMap() {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int t = 0; t < scores.length; t++) {
            m.put(teamName(t), scores[t]);
        }
        return m;
    }

    // ------------------------------------------------------------------ Ansicht

    /** Momentaufnahme für alle Teilnehmer (ohne Lösung, solange die Runde läuft). */
    public synchronized GameView view(long now) {
        List<GameView.TeamView> teams = new ArrayList<>();
        for (int t = 0; t < teamCount; t++) {
            String captainId = captain(t).map(Player::id).orElse(null);
            int team = t;
            List<GameView.PlayerView> members = players.values().stream()
                    .filter(p -> p.team() == team)
                    .map(p -> new GameView.PlayerView(p.id(), p.name(), p.id().equals(captainId), p.connected()))
                    .toList();
            int score = t < scores.length ? scores[t] : 0;
            teams.add(new GameView.TeamView(t, teamName(t), settings.teamNaming().color(t, nameOrder.get(t)), captainId, members, score));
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
            case INTRO, BUZZED -> Math.max(0, r.phaseEndsAt - now);
            case REVEALING, RESOLVED -> 0;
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

    private long teamSize(int team) {
        return players.values().stream().filter(p -> p.team() == team).count();
    }

    private int smallestTeam() {
        int best = 0;
        long bestSize = Long.MAX_VALUE;
        for (int t = 0; t < teamCount; t++) {
            long size = teamSize(t);
            if (size < bestSize) {
                best = t;
                bestSize = size;
            }
        }
        return best;
    }

    /**
     * Team für einen Spieler ohne Wunsch: das kleinste. Darf ein neues Team entstehen ({@code mayOpen}), dann
     * sobald alle bestehenden Teams {@link #AUTO_TEAM_SIZE} Spieler haben und das Maximum noch nicht erreicht ist.
     */
    private int autoTeam(boolean mayOpen) {
        int smallest = smallestTeam();
        if (mayOpen && teamSize(smallest) >= AUTO_TEAM_SIZE && teamCount < settings.maxTeams()) {
            return teamCount++;
        }
        return smallest;
    }

    /** Selbst gewähltes Team; die Nummer {@link #teamCount} gründet ein neues, solange das Maximum nicht erreicht ist. */
    private int chosenTeam(int team) {
        if (team == teamCount && teamCount < settings.maxTeams()) {
            return teamCount++;
        }
        if (team < 0 || team >= teamCount) {
            throw new GameException(team == teamCount
                    ? "Mehr als " + settings.maxTeams() + " Teams sind in diesem Spiel nicht erlaubt."
                    : "Diese Gruppe gibt es nicht.");
        }
        return team;
    }

    /**
     * Vor dem Start: Es müssen mindestens so viele Teams Spieler haben, wie der Spielleiter verlangt. Leere Teams
     * über dem Minimum fallen weg; bei automatischer Zuteilung werden die Teams noch einmal ausgeglichen, falls
     * jemand gegangen ist.
     */
    private void prepareTeams() {
        boolean auto = settings.teamAssignment() == TeamAssignment.AUTO;
        long occupied = players.values().stream().mapToInt(Player::team).distinct().count();
        long needed = settings.minTeams();
        if (auto ? players.size() < needed : occupied < needed) {
            throw new GameException("Es müssen mindestens " + needed + " Teams Spieler haben, bisher "
                    + (auto ? "sind erst " + players.size() + " Spieler da."
                            : (occupied == 1 ? "hat erst eines." : "haben erst " + occupied + ".")));
        }
        for (int t = teamCount - 1; t >= 0 && teamCount > (auto ? needed : 0); t--) {
            if (teamSize(t) == 0) {
                removeTeam(t);
            }
        }
        if (auto) {
            balanceTeams();
        }
    }

    private void removeTeam(int team) {
        for (Player p : players.values()) {
            if (p.team() > team) {
                p.moveTo(p.team() - 1);
            }
        }
        nameOrder.add(nameOrder.remove(team)); // die übrigen Teams behalten ihre Namen
        teamCount--;
    }

    /** Verschiebt die zuletzt Beigetretenen, bis sich die Teams um höchstens einen Spieler unterscheiden. */
    private void balanceTeams() {
        while (true) {
            int smallest = smallestTeam();
            int largest = 0;
            for (int t = 1; t < teamCount; t++) {
                if (teamSize(t) > teamSize(largest)) {
                    largest = t;
                }
            }
            if (teamSize(largest) - teamSize(smallest) <= 1) {
                return;
            }
            int from = largest;
            Player last = players.values().stream().filter(p -> p.team() == from).reduce((a, b) -> b).orElseThrow();
            last.moveTo(smallest);
        }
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
