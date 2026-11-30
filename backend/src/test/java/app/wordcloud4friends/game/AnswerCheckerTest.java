package app.wordcloud4friends.game;

import static org.assertj.core.api.Assertions.assertThat;

import app.wordcloud4friends.puzzle.Puzzle;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AnswerCheckerTest {

    private static Puzzle puzzle(String answer, String... accepted) {
        return new Puzzle("x", answer, List.of(accepted), 1, List.of());
    }

    @ParameterizedTest
    @CsvSource({
            "Fußball, fussball, true",
            "Fußball, FUSSBALL!, true",
            "Fußball, Fusball, true",
            "Märchen, maerchen, true",
            "Der Pate, pate, true",
            "Der Pate, Der Pate, true",
            "Zurück in die Zukunft, zurück in die zukumft, true",
            "Schlüssel- (zusammengesetzte Wörter), Schlüssel, true",
            "Rot, rot, true",
            "Rot, rat, false",
            "Schach, Schachtel, false",
            "Bienen, Honig, false",
            "Bienen, '', false",
    })
    void checksAnswers(String expected, String given, boolean correct) {
        assertThat(AnswerChecker.isCorrect(puzzle(expected), given)).isEqualTo(correct);
    }

    @ParameterizedTest
    @CsvSource({"Bienen, Imkerei, true", "Star Trek, TNG, true", "Star Trek, Star Wars, false"})
    void acceptsAlternativeAnswers(String answer, String given, boolean correct) {
        Puzzle p = answer.equals("Bienen") ? puzzle("Bienen", "Imkerei") : puzzle("Star Trek", "TNG", "Enterprise");
        assertThat(AnswerChecker.isCorrect(p, given)).isEqualTo(correct);
    }
}
