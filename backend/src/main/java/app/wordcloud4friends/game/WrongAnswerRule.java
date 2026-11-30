package app.wordcloud4friends.game;

/** Was nach einer falschen Antwort passiert. Die Wolke läuft für die anderen Teams immer weiter. */
public enum WrongAnswerRule {
    LOCK_TEAM("Team ist für die Runde gesperrt"),
    LOCK_TEAM_MINUS_POINTS("Team ist gesperrt und verliert Punkte");

    private final String label;

    WrongAnswerRule(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
