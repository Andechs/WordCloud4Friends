package app.wordcloud4friends.game;

/** Punkte: je schwerer die Gemeinsamkeit und je weniger Wörter zu sehen waren, desto mehr. */
public final class Scoring {

    public static final int WRONG_ANSWER_PENALTY = 50;

    private Scoring() {
    }

    /**
     * @param difficulty 1 bis 5
     * @param wordsShown wie viele Wörter beim Buzzern zu sehen waren (mindestens 1)
     * @param totalWords Gesamtzahl der Wörter des Rätsels
     */
    public static int points(int difficulty, int wordsShown, int totalWords) {
        int base = switch (difficulty) {
            case 5 -> 400;
            case 4 -> 250;
            case 3 -> 200;
            case 2 -> 150;
            default -> 100;
        };
        double factor = (double) (totalWords - wordsShown + 1) / totalWords;
        return Math.max(10, (int) Math.round(base * factor / 10.0) * 10);
    }
}
