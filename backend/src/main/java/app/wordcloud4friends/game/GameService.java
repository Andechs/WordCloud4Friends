package app.wordcloud4friends.game;

import app.wordcloud4friends.puzzle.Puzzle;
import app.wordcloud4friends.puzzle.PuzzleRepository;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Verwaltet die laufenden Spiele im Speicher. */
@Service
public class GameService {

    /** Ohne leicht verwechselbare Zeichen wie 0/O und 1/I. */
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 5;

    private final Map<String, Game> games = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final PuzzleRepository puzzles;
    private final Duration ttl;

    public GameService(PuzzleRepository puzzles, @Value("${wordcloud.game-ttl-hours:12}") long ttlHours) {
        this.puzzles = puzzles;
        this.ttl = Duration.ofHours(ttlHours);
    }

    public CreatedGame create() {
        Game game;
        do {
            game = new Game(randomCode(), puzzles.countByDifficulty());
        } while (games.putIfAbsent(game.code(), game) != null);
        return new CreatedGame(game.code(), game.hostToken());
    }

    public Optional<Game> find(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(games.get(code.strip().toUpperCase()));
    }

    public Game get(String code) {
        return find(code).orElseThrow(() -> new GameException("Ein Spiel mit dem Code „" + code + "“ gibt es nicht."));
    }

    public Collection<Game> all() {
        return games.values();
    }

    /** Startet das Spiel mit zufällig gemischten Rätseln. */
    public void start(Game game, long now) {
        List<Puzzle> shuffled = new ArrayList<>(puzzles.findAll());
        Collections.shuffle(shuffled, random);
        game.start(shuffled, now);
    }

    @Scheduled(fixedDelay = 15 * 60 * 1000)
    void removeExpired() {
        Instant limit = Instant.now().minus(ttl);
        games.values().removeIf(g -> g.createdAt().isBefore(limit));
    }

    private String randomCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        }
        return sb.toString();
    }

    public record CreatedGame(String code, String hostToken) {
    }
}
