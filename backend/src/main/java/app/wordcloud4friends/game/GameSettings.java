package app.wordcloud4friends.game;

import app.wordcloud4friends.puzzle.Puzzle;
import java.util.function.IntBinaryOperator;

/**
 * Vom Spielleiter einstellbare Parameter.
 *
 * @param teamCount Anzahl der Gruppen (1 bis {@link #MAX_TEAMS})
 * @param wordIntervalMs Abstand zwischen zwei eingeblendeten Wörtern
 * @param answerSeconds Zeit für die Antwort nach dem Buzzern
 * @param motionSpeed wie schnell die Wörter durch die Wolke wandern (0 = keine Bewegung, 10 = sehr schnell);
 *     ältere Wörter bewegen sich schneller als neue
 * @param rotation Drehung der Wörter von -3 bis +3: 0 = keine Drehung, positiv im Uhrzeigersinn,
 *     negativ gegen den Uhrzeigersinn; ältere Wörter drehen sich schneller
 * @param vibration 0 = keine, 1 = leichtes Zittern, 2 = leichtes Pulsieren,
 *     3 = Zittern, das mit dem Alter des Wortes stärker wird
 * @param minDifficulty leichteste Schwierigkeit, aus der Rätsel gezogen werden (fehlt sie, gilt 1)
 * @param maxDifficulty schwerste Schwierigkeit, aus der Rätsel gezogen werden (fehlt sie, gilt die höchste)
 */
public record GameSettings(
        int teamCount,
        TeamNaming teamNaming,
        BuzzerMode buzzerMode,
        WrongAnswerRule wrongAnswerRule,
        int rounds,
        int wordIntervalMs,
        int answerSeconds,
        int motionSpeed,
        int rotation,
        int vibration,
        int minDifficulty,
        int maxDifficulty) {

    public static final int MAX_TEAMS = 10;
    public static final int MAX_MOTION_SPEED = 10;
    public static final int MAX_ROTATION = 3;
    public static final int MAX_VIBRATION = 3;

    public GameSettings {
        if (minDifficulty == 0) {
            minDifficulty = Puzzle.MIN_DIFFICULTY;
        }
        if (maxDifficulty == 0) {
            maxDifficulty = Puzzle.MAX_DIFFICULTY;
        }
    }

    /** Ohne Schwierigkeitsbereich: alle Schwierigkeiten sind erlaubt. */
    public GameSettings(int teamCount, TeamNaming teamNaming, BuzzerMode buzzerMode, WrongAnswerRule wrongAnswerRule,
            int rounds, int wordIntervalMs, int answerSeconds, int motionSpeed, int rotation, int vibration) {
        this(teamCount, teamNaming, buzzerMode, wrongAnswerRule, rounds, wordIntervalMs, answerSeconds, motionSpeed,
                rotation, vibration, Puzzle.MIN_DIFFICULTY, Puzzle.MAX_DIFFICULTY);
    }

    public static GameSettings defaults() {
        return new GameSettings(2, TeamNaming.COLORS, BuzzerMode.ALL_PLAYERS, WrongAnswerRule.LOCK_TEAM, 5, 7000, 10, 5, -1, 2);
    }

    /** Prüft die Werte und wirft {@link GameException} mit einer verständlichen Meldung. */
    public void validate(IntBinaryOperator puzzleCountInRange) {
        check(teamCount >= 1 && teamCount <= MAX_TEAMS, "Es sind 1 bis " + MAX_TEAMS + " Gruppen möglich.");
        check(teamNaming != null, "Bitte ein Namensschema für die Gruppen wählen.");
        check(buzzerMode != null, "Bitte festlegen, wer buzzern darf.");
        check(wrongAnswerRule != null, "Bitte festlegen, was bei falschen Antworten passiert.");
        check(minDifficulty >= Puzzle.MIN_DIFFICULTY && maxDifficulty <= Puzzle.MAX_DIFFICULTY
                && minDifficulty <= maxDifficulty,
                "Die Schwierigkeit muss zwischen " + Puzzle.MIN_DIFFICULTY + " und " + Puzzle.MAX_DIFFICULTY
                        + " liegen, das Minimum darf nicht über dem Maximum liegen.");
        int puzzleCount = puzzleCountInRange.applyAsInt(minDifficulty, maxDifficulty);
        check(puzzleCount >= 1, "In diesem Schwierigkeitsbereich gibt es keine Rätsel.");
        check(rounds >= 1 && rounds <= puzzleCount, "Es sind 1 bis " + puzzleCount + " Runden möglich.");
        check(wordIntervalMs >= 1000 && wordIntervalMs <= 10000, "Der Wortabstand muss zwischen 1 und 10 Sekunden liegen.");
        check(motionSpeed >= 0 && motionSpeed <= MAX_MOTION_SPEED,
                "Das Bewegungstempo muss zwischen 0 und " + MAX_MOTION_SPEED + " liegen.");
        check(rotation >= -MAX_ROTATION && rotation <= MAX_ROTATION,
                "Die Rotation muss zwischen -" + MAX_ROTATION + " und +" + MAX_ROTATION + " liegen.");
        check(vibration >= 0 && vibration <= MAX_VIBRATION,
                "Die Vibration muss zwischen 0 und " + MAX_VIBRATION + " liegen.");
        check(answerSeconds >= 5 && answerSeconds <= 30, "Die Antwortzeit muss zwischen 5 und 30 Sekunden liegen.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameException(message);
        }
    }
}
