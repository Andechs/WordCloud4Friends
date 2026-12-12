package app.wordcloud4friends.puzzle;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.system.ApplicationHome;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;

/**
 * Lädt die Rätsel. Liegt die Datei {@code wordcloud.puzzles.file} (relativ = neben der JAR-Datei) vor, wird sie
 * verwendet, sonst die mitgelieferte {@code puzzles/puzzles-de.json} aus dem Classpath. Die externe Datei wird
 * regelmäßig auf Änderungen geprüft und ohne Neustart neu geladen. Ist sie fehlerhaft, bleiben die bisherigen
 * Rätsel aktiv.
 */
@Repository
public class PuzzleRepository {

    private static final Logger log = LoggerFactory.getLogger(PuzzleRepository.class);

    static final String RESOURCE = "puzzles/puzzles-de.json";

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final Path externalFile;
    private volatile List<Puzzle> puzzles;
    private volatile String source;
    /** Stand der externen Datei beim letzten Ladeversuch (auch bei Fehlschlag, damit nur einmal gewarnt wird). */
    private FileTime lastSeenModified;
    private long lastSeenSize = -1;

    /** Nur die mitgelieferten Rätsel aus dem Classpath. */
    public PuzzleRepository() {
        this((Path) null);
    }

    @Autowired
    public PuzzleRepository(@Value("${wordcloud.puzzles.file:puzzles/puzzles-de.json}") String file) {
        this(resolve(file));
    }

    PuzzleRepository(Path externalFile) {
        this.externalFile = externalFile;
        this.puzzles = loadClasspath();
        this.source = "classpath:" + RESOURCE;
        if (externalFile == null) {
            return;
        }
        if (Files.isRegularFile(externalFile)) {
            reloadIfChanged();
        } else {
            log.info("Keine externe Rätsel-Datei unter {} gefunden, verwende die mitgelieferten Rätsel", externalFile);
        }
        logLoaded();
    }

    public List<Puzzle> findAll() {
        return puzzles;
    }

    public Optional<Puzzle> findById(String id) {
        return puzzles.stream().filter(p -> p.id().equals(id)).findFirst();
    }

    public int count() {
        return puzzles.size();
    }

    /** Woher die aktuellen Rätsel stammen (Dateipfad oder {@code classpath:…}). */
    public String source() {
        return source;
    }

    /** Anzahl der Rätsel je Schwierigkeit; Index = Schwierigkeit, Index 0 bleibt leer. */
    public int[] countByDifficulty() {
        int[] counts = new int[Puzzle.MAX_DIFFICULTY + 1];
        puzzles.forEach(p -> counts[p.difficulty()]++);
        return counts;
    }

    /** Prüft alle 30 Sekunden, ob die externe Datei geändert, angelegt oder entfernt wurde. */
    @Scheduled(initialDelay = 30_000, fixedDelay = 30_000)
    public void checkForChanges() {
        if (externalFile == null) {
            return;
        }
        if (Files.isRegularFile(externalFile)) {
            if (reloadIfChanged()) {
                logLoaded();
            }
        } else if (lastSeenModified != null) {
            lastSeenModified = null;
            lastSeenSize = -1;
            puzzles = loadClasspath();
            source = "classpath:" + RESOURCE;
            log.warn("Externe Rätsel-Datei {} ist verschwunden, verwende wieder die mitgelieferten Rätsel", externalFile);
            logLoaded();
        }
    }

    /** Lädt die externe Datei neu, falls sie sich seit dem letzten Versuch geändert hat. */
    synchronized boolean reloadIfChanged() {
        FileTime modified;
        long size;
        try {
            modified = Files.getLastModifiedTime(externalFile);
            size = Files.size(externalFile);
        } catch (IOException e) {
            return false;
        }
        if (modified.equals(lastSeenModified) && size == lastSeenSize) {
            return false;
        }
        lastSeenModified = modified;
        lastSeenSize = size;
        try (InputStream in = Files.newInputStream(externalFile)) {
            List<Puzzle> loaded = parse(in);
            puzzles = loaded;
            source = externalFile.toString();
            return true;
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Rätsel-Datei {} ist fehlerhaft und wird ignoriert, es bleiben {} Rätsel aus {} aktiv: {}",
                    externalFile, puzzles.size(), source, e.getMessage());
            return false;
        }
    }

    private void logLoaded() {
        int[] counts = countByDifficulty();
        log.info("{} Rätsel geladen aus {} (je Stufe 1–5: {}, {}, {}, {}, {})", puzzles.size(), source,
                counts[1], counts[2], counts[3], counts[4], counts[5]);
    }

    private static List<Puzzle> loadClasspath() {
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
            return parse(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Rätsel-Datei " + RESOURCE + " konnte nicht gelesen werden", e);
        }
    }

    static List<Puzzle> parse(InputStream in) throws IOException {
        PuzzleFile file = MAPPER.readValue(in, PuzzleFile.class);
        if (file == null || file.puzzles() == null || file.puzzles().isEmpty()) {
            throw new IllegalArgumentException("keine Rätsel enthalten");
        }
        Set<String> ids = new HashSet<>();
        for (Puzzle p : file.puzzles()) {
            if (p == null || p.id() == null || p.id().isBlank()) {
                throw new IllegalArgumentException("Rätsel ohne id");
            }
            if (!ids.add(p.id())) {
                throw new IllegalArgumentException("doppelte id " + p.id());
            }
            if (p.answer() == null || p.answer().isBlank()) {
                throw new IllegalArgumentException("Rätsel " + p.id() + " hat keine Lösung");
            }
            if (p.difficulty() < Puzzle.MIN_DIFFICULTY || p.difficulty() > Puzzle.MAX_DIFFICULTY) {
                throw new IllegalArgumentException("Rätsel " + p.id() + " hat ungültige Stufe " + p.difficulty());
            }
            if (p.words() == null || p.words().isEmpty() || p.words().stream().anyMatch(Objects::isNull)) {
                throw new IllegalArgumentException("Rätsel " + p.id() + " hat keine Wörter");
            }
        }
        return List.copyOf(file.puzzles());
    }

    private static Path resolve(String file) {
        if (file == null || file.isBlank()) {
            return null;
        }
        Path path = Path.of(file);
        if (path.isAbsolute()) {
            return path;
        }
        return new ApplicationHome(PuzzleRepository.class).getDir().toPath().resolve(path).normalize();
    }

    record PuzzleFile(int version, String language, List<Puzzle> puzzles) {
    }
}
