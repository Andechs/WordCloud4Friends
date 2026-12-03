package app.wordcloud4friends.puzzle;

import java.util.List;

/**
 * Ein Rätsel: eine Gemeinsamkeit und die Wörter, die nacheinander eingeblendet werden.
 *
 * @param words von vage (zuerst eingeblendet) nach eindeutig (zuletzt) sortiert
 * @param difficulty 1 = leicht, 2 = mittel, 3 = schwer, 4 = sehr schwer, 5 = extrem schwer (Form des Wortes oder um zwei Ecken)
 */
public record Puzzle(String id, String answer, List<String> acceptedAnswers, int difficulty, List<String> words) {

    public static final int MIN_DIFFICULTY = 1;
    public static final int MAX_DIFFICULTY = 5;
}
