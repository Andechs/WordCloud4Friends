package app.wordcloud4friends.game;

import app.wordcloud4friends.puzzle.Puzzle;
import java.util.function.IntBinaryOperator;

/**
 * Vom Spielleiter einstellbare Parameter.
 *
 * @param minTeams so viele Teams gibt es mindestens; das Spiel startet erst, wenn sie alle Spieler haben
 * @param maxTeams so viele Teams gibt es höchstens (bis {@link #MAX_TEAMS}); dazwischen entstehen Teams,
 *     wenn Spieler ein neues gründen oder bei automatischer Zuteilung genug Spieler da sind
 * @param teamAssignment ob Spieler ihr Team selbst wählen oder automatisch zugeteilt werden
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
        int minTeams,
        int maxTeams,
        TeamAssignment teamAssignment,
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
        if (teamAssignment == null) {
            teamAssignment = TeamAssignment.CHOOSE;
        }
        if (minDifficulty == 0) {
            minDifficulty = Puzzle.MIN_DIFFICULTY;
        }
        if (maxDifficulty == 0) {
            maxDifficulty = Puzzle.MAX_DIFFICULTY;
        }
    }

    /** Feste Teamanzahl, Spieler wählen selbst. */
    public GameSettings(int teamCount, TeamNaming teamNaming, BuzzerMode buzzerMode, WrongAnswerRule wrongAnswerRule,
            int rounds, int wordIntervalMs, int answerSeconds, int motionSpeed, int rotation, int vibration,
            int minDifficulty, int maxDifficulty) {
        this(teamCount, teamCount, TeamAssignment.CHOOSE, teamNaming, buzzerMode, wrongAnswerRule, rounds,
                wordIntervalMs, answerSeconds, motionSpeed, rotation, vibration, minDifficulty, maxDifficulty);
    }

    /** Feste Teamanzahl, Spieler wählen selbst, alle Schwierigkeiten sind erlaubt. */
    public GameSettings(int teamCount, TeamNaming teamNaming, BuzzerMode buzzerMode, WrongAnswerRule wrongAnswerRule,
            int rounds, int wordIntervalMs, int answerSeconds, int motionSpeed, int rotation, int vibration) {
        this(teamCount, teamNaming, buzzerMode, wrongAnswerRule, rounds, wordIntervalMs, answerSeconds, motionSpeed,
                rotation, vibration, Puzzle.MIN_DIFFICULTY, Puzzle.MAX_DIFFICULTY);
    }

    public static GameSettings defaults() {
        return new GameSettings(2, 4, TeamAssignment.CHOOSE, TeamNaming.COLORS, BuzzerMode.ALL_PLAYERS,
                WrongAnswerRule.LOCK_TEAM, 5, 7000, 10, 5, -1, 2, Puzzle.MIN_DIFFICULTY, Puzzle.MAX_DIFFICULTY);
    }

    /** Kopie mit anderer Teamanzahl und Zuteilung. */
    public GameSettings withTeams(int min, int max, TeamAssignment assignment) {
        return new GameSettings(min, max, assignment, teamNaming, buzzerMode, wrongAnswerRule, rounds, wordIntervalMs,
                answerSeconds, motionSpeed, rotation, vibration, minDifficulty, maxDifficulty);
    }

    /** Kopie mit anderem Namensschema. */
    public GameSettings withNaming(TeamNaming naming) {
        return new GameSettings(minTeams, maxTeams, teamAssignment, naming, buzzerMode, wrongAnswerRule, rounds,
                wordIntervalMs, answerSeconds, motionSpeed, rotation, vibration, minDifficulty, maxDifficulty);
    }

    /** Prüft die Werte und wirft {@link GameException} mit einer verständlichen Meldung. */
    public void validate(IntBinaryOperator puzzleCountInRange) {
        check(minTeams >= 1 && maxTeams <= MAX_TEAMS && minTeams <= maxTeams,
                "Es sind 1 bis " + MAX_TEAMS + " Teams möglich, das Minimum darf nicht über dem Maximum liegen.");
        check(teamNaming != null, "Bitte ein Namensschema für die Gruppen wählen.");
        check(maxTeams <= teamNaming.maxTeams(),
                "„" + teamNaming.label() + "“ reicht nur für höchstens " + teamNaming.maxTeams() + " Teams.");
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
