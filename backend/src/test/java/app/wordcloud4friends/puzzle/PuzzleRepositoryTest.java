package app.wordcloud4friends.puzzle;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import org.junit.jupiter.api.Test;

class PuzzleRepositoryTest {

    private final PuzzleRepository repository = new PuzzleRepository();

    @Test
    void loadsTwentyPuzzlesWithTwentyDistinctWords() {
        assertThat(repository.count()).isEqualTo(20);
        for (Puzzle p : repository.findAll()) {
            assertThat(p.words()).as(p.id()).hasSize(20);
            assertThat(new HashSet<>(p.words())).as(p.id()).hasSize(20);
            assertThat(p.difficulty()).as(p.id()).isBetween(1, 4);
            assertThat(p.answer()).as(p.id()).isNotBlank();
        }
    }

    @Test
    void idsAreUnique() {
        assertThat(repository.findAll()).extracting(Puzzle::id).doesNotHaveDuplicates();
        assertThat(repository.findById("bienen")).isPresent();
    }
}
