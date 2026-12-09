package app.wordcloud4friends.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Wie die Gruppen heißen. Der Spielleiter wählt das Schema aus.
 * Ein Schema kann zu jedem Namen eine feste Farbe mitbringen (z. B. Eissorten, Harry-Potter-Häuser);
 * ohne feste Farben bekommen die Teams der Reihe nach die Farben aus {@link #TEAM_COLORS}.
 */
public enum TeamNaming {
    COLORS("Farben", List.of("Rot", "Blau", "Grün", "Gelb", "Orange", "Lila", "Pink", "Türkis", "Weiß", "Schwarz"),
            List.of("#e53935", "#1e88e5", "#43a047", "#fdd835", "#fb8c00",
                    "#8e24aa", "#ec407a", "#00acc1", "#eceff1", "#424242")),
    CAPTAIN("Name des Teamkapitäns", List.of()),
    FABLES("Fabelwesen", List.of("Drachen", "Einhörner", "Greife", "Phönixe", "Kraken",
            "Zentauren", "Kobolde", "Trolle", "Feen", "Yetis")),
    ICE_CREAM("Eissorten", List.of("Vanille", "Schokolade", "Erdbeere", "Stracciatella", "Pistazie",
            "Zitrone", "Haselnuss", "Mango", "Malaga", "Himbeere"),
            List.of("#f3e5ab", "#a0643c", "#f25c78", "#f7f3ea", "#93c572",
                    "#fff35c", "#c8a27c", "#ffad33", "#b5677d", "#d81b60")),
    HOGWARTS("Harry-Potter-Häuser", List.of("Gryffindor", "Slytherin", "Ravenclaw", "Hufflepuff"),
            List.of("#d32f2f", "#2e9d57", "#4a7fd6", "#f2c12e")),
    BANDS("Bekannte Bands", List.of("The Beatles", "ABBA", "Queen", "Die Toten Hosen", "The Rolling Stones",
            "Coldplay", "Kraftwerk", "Metallica", "U2", "Die Ärzte")),
    CAR_BRANDS("Automarken", List.of("Audi", "BMW", "Mercedes", "Porsche", "Volkswagen", "Ferrari", "Toyota",
            "Volvo", "Tesla", "Lamborghini", "Opel", "Fiat")),
    DESTINATIONS("Urlaubsziele", List.of("Mallorca", "Paris", "New York", "Rom", "Barcelona", "Kreta", "Malediven",
            "Bali", "Gardasee", "Sylt", "Kapstadt", "Tokio")),
    APPLIANCES("Elektrogeräte", List.of("Toaster", "Staubsauger", "Föhn", "Mixer", "Kühlschrank", "Waschmaschine",
            "Mikrowelle", "Wasserkocher", "Bügeleisen", "Kaffeemaschine", "Fernseher", "Spülmaschine"));

    /** Anzeigefarben der Gruppen für Schemata ohne feste Farben, nach Teamnummer. */
    public static final List<String> TEAM_COLORS = List.of(
            "#e53935", "#1e88e5", "#43a047", "#fdd835", "#fb8c00",
            "#8e24aa", "#ec407a", "#00acc1", "#eceff1", "#424242");

    private final String label;
    private final List<String> names;
    /** feste Farbe je Name (gleiche Reihenfolge wie names) oder leer */
    private final List<String> colors;

    TeamNaming(String label, List<String> names) {
        this(label, names, List.of());
    }

    TeamNaming(String label, List<String> names, List<String> colors) {
        if (!colors.isEmpty() && colors.size() != names.size()) {
            throw new IllegalArgumentException(name() + ": zu jedem Namen genau eine Farbe");
        }
        this.label = label;
        this.names = names;
        this.colors = colors;
    }

    public String label() {
        return label;
    }

    /** Wie viele Namen das Schema hat (0 beim Kapitäns-Schema, dessen Namen sich aus den Spielern ergeben). */
    public int size() {
        return names.size();
    }

    /** Für wie viele Teams das Schema reicht (Harry-Potter-Häuser: 4). */
    public int maxTeams() {
        return names.isEmpty() ? GameSettings.MAX_TEAMS : Math.min(names.size(), GameSettings.MAX_TEAMS);
    }

    /** Ob jeder Name eine feste Farbe hat. */
    public boolean hasFixedColors() {
        return !colors.isEmpty();
    }

    /**
     * Zufällige Reihenfolge der Namen für ein Spiel, damit nicht immer „Rot“ und „Blau“ drankommen.
     * Beim Kapitäns-Schema bleibt die Reihenfolge fest. Es gibt immer mindestens {@link GameSettings#MAX_TEAMS} Einträge;
     * gemischt werden nur die echten Namen, damit die ersten {@link #maxTeams()} Teams immer einen Namen bekommen.
     */
    public List<Integer> randomOrder(Random random) {
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < Math.max(size(), GameSettings.MAX_TEAMS); i++) {
            order.add(i);
        }
        if (this != CAPTAIN) {
            Collections.shuffle(order.subList(0, size()), random);
        }
        return order;
    }

    /**
     * Name an Position {@code slot} des Schemas (siehe {@link #randomOrder}); {@code captainName} darf null sein,
     * solange niemand beigetreten ist. {@code index} ist die Nummer des Teams im Spiel.
     */
    public String teamName(int index, int slot, String captainName) {
        if (this == CAPTAIN) {
            return captainName == null ? "Team " + (index + 1) : "Team " + captainName;
        }
        return names.get(slot);
    }

    /** Name in fester Reihenfolge, Team {@code index} bekommt den {@code index}-ten Namen. */
    public String teamName(int index, String captainName) {
        return teamName(index, index, captainName);
    }

    /** Anzeigefarbe: feste Farbe des Namens, falls das Schema eine hat, sonst nach Teamnummer. */
    public String color(int index, int slot) {
        return hasFixedColors() && slot < colors.size() ? colors.get(slot) : TEAM_COLORS.get(index);
    }
}
