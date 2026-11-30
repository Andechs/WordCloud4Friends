package app.wordcloud4friends.game;

import java.util.List;

/** Was alle Teilnehmer über ein Spiel sehen dürfen (ohne Host-Token und ohne Lösung der laufenden Runde). */
public record GameView(
        String code,
        GameState state,
        GameSettings settings,
        List<TeamView> teams,
        int playerCount,
        int maxPlayers,
        RoundView round) {

    public record TeamView(int index, String name, String color, String captainId, List<PlayerView> players,
                           int score) {
    }

    public record PlayerView(String id, String name, boolean captain, boolean connected) {
    }

    /**
     * @param key eindeutig je Runde, damit Clients die Wolke beim Rundenwechsel neu aufbauen
     * @param phase INTRO, REVEALING, BUZZED oder RESOLVED
     * @param words bisher eingeblendete Wörter, ältestes zuerst
     * @param remainingMs Restzeit der aktuellen Phase (Ansage, Antwort, Lösungsanzeige)
     */
    public record RoundView(String key, int number, int totalRounds, String phase, int difficulty, int totalWords,
                            List<String> words, long remainingMs, BuzzView buzz, List<Integer> lockedTeams,
                            WrongView lastWrong, ResultView result) {
    }

    public record BuzzView(String playerId, String name, int team) {
    }

    public record WrongView(String name, int team, String answer) {
    }

    /** {@code team} ist null, wenn niemand die Lösung gefunden hat. */
    public record ResultView(String solution, String playerName, Integer team, int points, String givenAnswer) {
    }

    public record Secret(String answer, List<String> acceptedAnswers) {
    }
}
