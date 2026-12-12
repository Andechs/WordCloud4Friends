package app.wordcloud4friends.puzzle;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PuzzleRepositoryTest {

    private final PuzzleRepository repository = new PuzzleRepository();

    @Test
    void loadsPuzzlesWithTwentyDistinctWords() {
        assertThat(repository.count()).isGreaterThanOrEqualTo(20);
        for (int difficulty = 1; difficulty <= 5; difficulty++) {
            assertThat(repository.countByDifficulty()[difficulty]).as("Stufe " + difficulty).isGreaterThanOrEqualTo(20);
        }
        for (Puzzle p : repository.findAll()) {
            assertThat(p.words()).as(p.id()).hasSize(20);
            assertThat(new HashSet<>(p.words())).as(p.id()).hasSize(20);
            assertThat(p.difficulty()).as(p.id()).isBetween(1, 5);
            assertThat(p.answer()).as(p.id()).isNotBlank();
        }
    }

    @Test
    void idsAreUnique() {
        assertThat(repository.findAll()).extracting(Puzzle::id).doesNotHaveDuplicates();
        assertThat(repository.findById("bienen")).isPresent();
    }

    private static final String ONE_PUZZLE = """
            {"version":1,"language":"de","puzzles":[
              {"id":"extern","answer":"Test","acceptedAnswers":[],"difficulty":2,"words":["a","b","c"]}
            ]}
            """;

    @Test
    void fallsBackToClasspathWhenExternalFileIsMissing(@TempDir Path dir) {
        PuzzleRepository repo = new PuzzleRepository(dir.resolve("fehlt.json"));
        assertThat(repo.count()).isEqualTo(repository.count());
        assertThat(repo.source()).startsWith("classpath:");
    }

    @Test
    void loadsExternalFileAndReloadsOnChange(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("puzzles-de.json");
        Files.writeString(file, ONE_PUZZLE);
        PuzzleRepository repo = new PuzzleRepository(file);
        assertThat(repo.count()).isEqualTo(1);
        assertThat(repo.findById("extern")).isPresent();
        assertThat(repo.source()).isEqualTo(file.toString());

        Files.writeString(file, ONE_PUZZLE.replace("extern", "neu"));
        Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + 5_000));
        repo.checkForChanges();
        assertThat(repo.findById("neu")).isPresent();
        assertThat(repo.findById("extern")).isEmpty();

        Files.delete(file);
        repo.checkForChanges();
        assertThat(repo.count()).isEqualTo(repository.count());
    }

    @Test
    void keepsCurrentPuzzlesWhenExternalFileIsBroken(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("puzzles-de.json");
        Files.writeString(file, ONE_PUZZLE);
        PuzzleRepository repo = new PuzzleRepository(file);

        Files.writeString(file, ONE_PUZZLE.replace("\"difficulty\":2", "\"difficulty\":9"));
        Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + 5_000));
        repo.checkForChanges();
        assertThat(repo.findById("extern")).isPresent();

        Files.writeString(file, "{ kaputt");
        Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis() + 10_000));
        repo.checkForChanges();
        assertThat(repo.findById("extern")).isPresent();
    }

    @Test
    void brokenExternalFileAtStartupUsesClasspath(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("puzzles-de.json");
        Files.writeString(file, "[]");
        PuzzleRepository repo = new PuzzleRepository(file);
        assertThat(repo.count()).isEqualTo(repository.count());
    }
}
