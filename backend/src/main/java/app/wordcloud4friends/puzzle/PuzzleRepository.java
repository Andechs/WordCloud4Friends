package app.wordcloud4friends.puzzle;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Repository;

/** Lädt die Rätsel beim Start aus {@code puzzles/puzzles-de.json}. */
@Repository
public class PuzzleRepository {

    static final String RESOURCE = "puzzles/puzzles-de.json";

    private final List<Puzzle> puzzles;

    public PuzzleRepository() {
        this(RESOURCE);
    }

    PuzzleRepository(String resource) {
        ObjectMapper mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        try (InputStream in = new ClassPathResource(resource).getInputStream()) {
            PuzzleFile file = mapper.readValue(in, PuzzleFile.class);
            this.puzzles = List.copyOf(file.puzzles());
        } catch (IOException e) {
            throw new UncheckedIOException("Rätsel-Datei " + resource + " konnte nicht gelesen werden", e);
        }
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

    /** Anzahl der Rätsel je Schwierigkeit; Index = Schwierigkeit, Index 0 bleibt leer. */
    public int[] countByDifficulty() {
        int[] counts = new int[Puzzle.MAX_DIFFICULTY + 1];
        puzzles.forEach(p -> counts[p.difficulty()]++);
        return counts;
    }

    record PuzzleFile(int version, String language, List<Puzzle> puzzles) {
    }
}
