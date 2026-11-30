package app.wordcloud4friends.game;

import app.wordcloud4friends.puzzle.Puzzle;
import java.util.HashSet;
import java.util.Set;

/** Zustand einer Runde. Wird nur von {@link Game} unter dessen Sperre verändert. */
final class Round {

    enum Phase {
        /** Kurze Ansage „Runde x von y“. */
        INTRO,
        /** Wörter werden im Takt eingeblendet. */
        REVEALING,
        /** Jemand hat gebuzzert, die Wolke ist eingefroren. */
        BUZZED,
        /** Lösung wird gezeigt. */
        RESOLVED
    }

    record Buzz(String playerId, String name, int team, int wordsShown) {
    }

    record WrongAnswer(String playerId, String name, int team, String text, int wordsShown, int penalty) {
    }

    record Result(String solution, String playerName, Integer team, int points, String givenAnswer) {
    }

    final int number;
    final Puzzle puzzle;
    Phase phase = Phase.INTRO;
    long phaseEndsAt;
    long nextRevealAt;
    int revealed;
    Buzz buzz;
    WrongAnswer lastWrong;
    Result result;
    final Set<Integer> lockedTeams = new HashSet<>();

    Round(int number, Puzzle puzzle) {
        this.number = number;
        this.puzzle = puzzle;
    }
}
