package app.wordcloud4friends.game;

import java.util.List;

/** Wie die Gruppen heißen. Der Spielleiter wählt das Schema aus. */
public enum TeamNaming {
    COLORS("Farben", List.of("Rot", "Blau", "Grün", "Gelb", "Orange", "Lila", "Pink", "Türkis", "Weiß", "Schwarz")),
    CAPTAIN("Name des Teamkapitäns", List.of()),
    FABLES("Fabelwesen", List.of("Drachen", "Einhörner", "Greife", "Phönixe", "Kraken",
            "Zentauren", "Kobolde", "Trolle", "Feen", "Yetis")),
    ICE_CREAM("Eissorten", List.of("Vanille", "Schokolade", "Erdbeere", "Stracciatella", "Pistazie",
            "Zitrone", "Haselnuss", "Mango", "Malaga", "Himbeere")),
    BANDS("Bekannte Bands", List.of("The Beatles", "ABBA", "Queen", "Die Toten Hosen", "The Rolling Stones",
            "Coldplay", "Kraftwerk", "Metallica", "U2", "Die Ärzte"));

    /** Anzeigefarben der Gruppen, unabhängig vom Namensschema. */
    public static final List<String> TEAM_COLORS = List.of(
            "#e53935", "#1e88e5", "#43a047", "#fdd835", "#fb8c00",
            "#8e24aa", "#ec407a", "#00acc1", "#eceff1", "#424242");

    private final String label;
    private final List<String> names;

    TeamNaming(String label, List<String> names) {
        this.label = label;
        this.names = names;
    }

    public String label() {
        return label;
    }

    /** Name der Gruppe {@code index}; {@code captainName} darf null sein, solange niemand beigetreten ist. */
    public String teamName(int index, String captainName) {
        if (this == CAPTAIN) {
            return captainName == null ? "Team " + (index + 1) : "Team " + captainName;
        }
        return names.get(index);
    }
}
