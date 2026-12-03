package app.wordcloud4friends.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.wordcloud4friends.puzzle.Puzzle;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class DifficultyRangeTest {

    /** Je Schwierigkeit 1 bis 4: 5, 4, 3 und 2 Rätsel. */
    private final Game game = new Game("ABCDE", new int[] {0, 5, 4, 3, 2});

    @Test
    void defaultsAllowEveryDifficulty() {
        GameSettings d = GameSettings.defaults();
        assertThat(d.minDifficulty()).isEqualTo(1);
        assertThat(d.maxDifficulty()).isEqualTo(Puzzle.MAX_DIFFICULTY);
    }

    @Test
    void missingRangeFromOldClientsMeansEveryDifficulty() {
        GameSettings d = GameSettings.defaults();
        GameSettings s = new GameSettings(2, d.teamNaming(), d.buzzerMode(), d.wrongAnswerRule(), 5, 7000, 10, 5, -1, 2, 0, 0);
        assertThat(s.minDifficulty()).isEqualTo(1);
        assertThat(s.maxDifficulty()).isEqualTo(4);
    }

    @Test
    void countsPuzzlesInRange() {
        assertThat(game.puzzleCount(1, 4)).isEqualTo(14);
        assertThat(game.puzzleCount(3, 4)).isEqualTo(5);
        assertThat(game.puzzleCount(4, 4)).isEqualTo(2);
        assertThat(game.puzzleCount(2, 2)).isEqualTo(4);
    }

    @Test
    void roundsMustFitTheRange() {
        game.updateSettings(range(3, 4, 5));
        assertThat(game.settings().minDifficulty()).isEqualTo(3);
        assertThatThrownBy(() -> game.updateSettings(range(3, 4, 6))).hasMessageContaining("1 bis 5 Runden");
    }

    @Test
    void rejectsInvalidRange() {
        assertThatThrownBy(() -> game.updateSettings(range(3, 2, 1))).hasMessageContaining("Schwierigkeit");
        assertThatThrownBy(() -> game.updateSettings(range(1, 5, 1))).hasMessageContaining("Schwierigkeit");
        Game noHardPuzzles = new Game("XYZAB", new int[] {0, 5, 4, 3, 0});
        assertThatThrownBy(() -> noHardPuzzles.updateSettings(range(4, 4, 1))).hasMessageContaining("keine Rätsel");
    }

    @Test
    void startDrawsOnlyPuzzlesFromTheRange() {
        game.join("Anna", 0);
        game.updateSettings(range(3, 4, 2));
        List<Puzzle> shuffled = List.of(puzzle("a", 1), puzzle("b", 2), puzzle("c", 4), puzzle("d", 1), puzzle("e", 3));
        game.start(shuffled, 0);
        assertThat(game.view(0).round().difficulty()).isEqualTo(4);
    }

    @Test
    void startFailsIfTooFewPuzzlesInRange() {
        game.join("Anna", 0);
        game.updateSettings(range(4, 4, 2));
        List<Puzzle> shuffled = List.of(puzzle("a", 1), puzzle("b", 4), puzzle("c", 3));
        assertThatThrownBy(() -> game.start(shuffled, 0)).hasMessageContaining("Schwierigkeitsbereich");
    }

    private static GameSettings range(int min, int max, int rounds) {
        GameSettings d = GameSettings.defaults();
        return new GameSettings(2, d.teamNaming(), d.buzzerMode(), d.wrongAnswerRule(), rounds, 7000, 10, 5, -1, 2, min, max);
    }

    private static Puzzle puzzle(String id, int difficulty) {
        return new Puzzle(id, id, List.of(), difficulty, IntStream.rangeClosed(1, 20).mapToObj(i -> "w" + i).toList());
    }
}
