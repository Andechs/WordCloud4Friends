package app.wordcloud4friends.game;

import java.util.UUID;

public final class Player {

    private final String id = UUID.randomUUID().toString();
    private final String name;
    private int team;
    private boolean connected = true;
    private long disconnectedAt;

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

    public boolean connected() {
        return connected;
    }

    long disconnectedAt() {
        return disconnectedAt;
    }

    void moveTo(int team) {
        this.team = team;
    }

    void setConnected(boolean connected, long now) {
        this.connected = connected;
        this.disconnectedAt = connected ? 0 : now;
    }
}
