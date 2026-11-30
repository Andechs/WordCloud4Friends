package app.wordcloud4friends.game;

import app.wordcloud4friends.puzzle.Puzzle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Prüft Antworten tolerant: Groß-/Kleinschreibung, Umlaute, Artikel, Satzzeichen und kleine Tippfehler
 * spielen keine Rolle.
 */
public final class AnswerChecker {

    private AnswerChecker() {
    }

    public static boolean isCorrect(Puzzle puzzle, String answer) {
        String given = normalize(answer);
        if (given.isEmpty()) {
            return false;
        }
        List<String> candidates = new ArrayList<>();
        candidates.add(puzzle.answer());
        if (puzzle.acceptedAnswers() != null) {
            candidates.addAll(puzzle.acceptedAnswers());
        }
        for (String candidate : candidates) {
            String expected = normalize(candidate);
            if (!expected.isEmpty() && levenshtein(given, expected) <= tolerance(expected.length())) {
                return true;
            }
        }
        return false;
    }

    /** Kleinbuchstaben, Umlaute ausgeschrieben, ohne Klammerzusatz, Artikel und Sonderzeichen. */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String s = text.toLowerCase(Locale.GERMAN)
                .replaceAll("\\(.*?\\)", " ")
                .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
                .strip();
        s = s.replaceFirst("^(der|die|das|the|ein|eine) ", "");
        return s.replaceAll("[^a-z0-9]", "");
    }

    static int tolerance(int length) {
        if (length >= 9) {
            return 2;
        }
        return length >= 5 ? 1 : 0;
    }

    static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] curr = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            curr[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[b.length()];
    }
}
