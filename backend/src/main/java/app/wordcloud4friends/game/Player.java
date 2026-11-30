package app.wordcloud4friends.game;

import java.util.UUID;

public final class Player {

    private final String id = UUID.randomUUID().toString();
    private final String name;
    private int team;

    Player(String name, int team) {
        this.name = name;
        this.team = team;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public int team() {
        return team;
    }

    void moveTo(int team) {
        this.team = team;
    }
}
