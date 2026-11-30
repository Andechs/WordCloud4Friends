package app.wordcloud4friends.game;

/** Wer im Team den Buzzer drücken darf. */
public enum BuzzerMode {
    ALL_PLAYERS("Alle Spieler"),
    CAPTAIN_ONLY("Nur Teamkapitän");

    private final String label;

    BuzzerMode(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
