package app.wordcloud4friends.game;

/** Wie die Spieler in die Teams kommen. */
public enum TeamAssignment {
    CHOOSE("Spieler wählen ihr Team selbst"),
    AUTO("Automatisch und ausgeglichen zuteilen");

    private final String label;

    TeamAssignment(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
