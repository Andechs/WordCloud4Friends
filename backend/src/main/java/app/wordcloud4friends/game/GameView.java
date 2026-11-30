package app.wordcloud4friends.game;

import java.util.List;

/** Was alle Teilnehmer über ein Spiel sehen dürfen (ohne Host-Token). */
public record GameView(
        String code,
        GameState state,
        GameSettings settings,
        List<TeamView> teams,
        int playerCount,
        int maxPlayers) {

    public record TeamView(int index, String name, String color, String captainId, List<PlayerView> players) {
    }

    public record PlayerView(String id, String name, boolean captain) {
    }
}
