package app.wordcloud4friends.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.wordcloud4friends.puzzle.Puzzle;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GameRoundTest {

    private static final Puzzle BEES = puzzle("bienen", "Bienen", List.of("Imkerei"), 1);
    private static final Puzzle CHESS = puzzle("schach", "Schach", List.of(), 2);

    private final Game game = new Game("ABCDE", 20);
    private Player anna;
    private Player ben;
    private Player carla;
    private long now = 0;

    @BeforeEach
    void setUp() {
        anna = game.join("Anna", 0);
        ben = game.join("Ben", 0);
        carla = game.join("Carla", 1);
        settings(BuzzerMode.ALL_PLAYERS, WrongAnswerRule.LOCK_TEAM, 2);
    }

    @Test
    void revealsWordsInTheConfiguredRhythm() {
        startAndReveal();
        assertThat(round().words()).containsExactly("w1");
        advance(2500);
        assertThat(round().words()).containsExactly("w1", "w2");
        advance(1000);
        assertThat(round().words()).hasSize(2);
    }

    @Test
    void buzzFreezesTheCloudAndCorrectAnswerScores() {
        startAndReveal();
        advance(2500);
        advance(2500); // 3 Wörter zu sehen
        game.buzz(ben.id(), now);
        assertThat(round().phase()).isEqualTo("BUZZED");
        assertThat(round().buzz().name()).isEqualTo("Ben");

        advance(5000); // eingefroren: keine neuen Wörter
        assertThat(round().words()).hasSize(3);

        game.answer(ben.id(), "  bienen ", now);
        assertThat(round().phase()).isEqualTo("RESOLVED");
        assertThat(round().result().team()).isZero();
        assertThat(round().result().points()).isEqualTo(Scoring.points(1, 3, 20));
        assertThat(game.view(now).teams().get(0).score()).isEqualTo(90);
    }

    @Test
    void wrongAnswerLocksTeamAndCloudContinues() {
        startAndReveal();
        game.buzz(anna.id(), now);
        game.answer(anna.id(), "Honig", now);

        assertThat(round().phase()).isEqualTo("REVEALING");
        assertThat(round().lockedTeams()).containsExactly(0);
        assertThat(round().lastWrong().answer()).isEqualTo("Honig");
        assertThatThrownBy(() -> game.buzz(ben.id(), now)).hasMessageContaining("gesperrt");
        advance(2500);
        assertThat(round().words()).as("Wolke läuft nach falscher Antwort weiter").hasSize(2);

        game.buzz(carla.id(), now);
        game.answer(carla.id(), "Imkerei", now);
        assertThat(round().result().playerName()).isEqualTo("Carla");
    }

    @Test
    void answerTimeoutCountsAsWrong() {
        startAndReveal();
        game.buzz(anna.id(), now);
        advance(9_999);
        assertThat(round().phase()).isEqualTo("BUZZED");
        advance(1);
        assertThat(round().phase()).isEqualTo("REVEALING");
        assertThat(round().lockedTeams()).containsExactly(0);
    }

    @Test
    void roundEndsWhenAllTeamsAreLocked() {
        startAndReveal();
        game.buzz(anna.id(), now);
        game.answer(anna.id(), "falsch", now);
        game.buzz(carla.id(), now);
        game.answer(carla.id(), "auch falsch", now);
        assertThat(round().phase()).isEqualTo("RESOLVED");
        assertThat(round().result().team()).isNull();
        assertThat(round().result().solution()).isIn("Bienen", "Schach");
    }

    @Test
    void roundEndsUnsolvedAfterLastWord() {
        startAndReveal();
        for (int i = 0; i < 20; i++) {
            advance(2500);
        }
        assertThat(round().phase()).isEqualTo("RESOLVED");
        assertThat(round().words()).hasSize(20);
    }

    @Test
    void minusPointsWhenConfigured() {
        settings(BuzzerMode.ALL_PLAYERS, WrongAnswerRule.LOCK_TEAM_MINUS_POINTS, 2);
        startAndReveal();
        game.buzz(anna.id(), now);
        game.answer(anna.id(), "falsch", now);
        assertThat(game.view(now).teams().get(0).score()).isEqualTo(-Scoring.WRONG_ANSWER_PENALTY);
    }

    @Test
    void hostCanAcceptAWrongAnswerAndPenaltyIsRefunded() {
        settings(BuzzerMode.ALL_PLAYERS, WrongAnswerRule.LOCK_TEAM_MINUS_POINTS, 2);
        startAndReveal();
        game.buzz(anna.id(), now);
        game.answer(anna.id(), "Honigsammler", now);
        game.acceptLastAnswer(now);
        assertThat(round().phase()).isEqualTo("RESOLVED");
        assertThat(round().result().playerName()).isEqualTo("Anna");
        assertThat(game.view(now).teams().get(0).score()).isEqualTo(Scoring.points(round().difficulty(), 1, 20));
    }

    @Test
    void captainOnlyMode() {
        settings(BuzzerMode.CAPTAIN_ONLY, WrongAnswerRule.LOCK_TEAM, 2);
        startAndReveal();
        assertThatThrownBy(() -> game.buzz(ben.id(), now)).hasMessageContaining("Teamkapitän");
        game.buzz(anna.id(), now);
        assertThat(round().buzz().name()).isEqualTo("Anna");
    }

    @Test
    void secondBuzzIsTooLate() {
        startAndReveal();
        game.buzz(anna.id(), now);
        assertThatThrownBy(() -> game.buzz(carla.id(), now)).hasMessageContaining("schneller");
        assertThatThrownBy(() -> game.answer(carla.id(), "Bienen", now)).hasMessageContaining("nicht dran");
    }

    @Test
    void playsAllRoundsAndFinishes() {
        startAndReveal();
        assertThat(round().number()).isEqualTo(1);
        game.skipRound(now);
        assertThat(round().phase()).isEqualTo("RESOLVED");
        advance(60_000);
        assertThat(round().number()).as("Lösung bleibt stehen, bis der Spielleiter weiterklickt").isEqualTo(1);
        assertThat(round().phase()).isEqualTo("RESOLVED");
        game.skipRound(now);
        assertThat(round().number()).isEqualTo(2);
        assertThat(round().phase()).isEqualTo("INTRO");
        game.skipRound(now);
        game.skipRound(now);
        assertThat(game.state()).isEqualTo(GameState.FINISHED);
    }

    @Test
    void solutionIsHiddenFromViewWhileRoundRuns() {
        startAndReveal();
        assertThat(round().result()).isNull();
        assertThat(game.secret().answer()).isIn("Bienen", "Schach");
    }

    @Test
    void playerCanRejoinAfterReloadAndLobbyRemovesGhosts() {
        Game lobby = new Game("XYZAB", 20);
        Player p = lobby.join("Dora", null);
        lobby.disconnect(p.id(), 0);
        assertThat(lobby.rejoin(p.id()).name()).isEqualTo("Dora");
        lobby.disconnect(p.id(), 0);
        assertThat(lobby.tick(Game.LOBBY_RECONNECT_MS + 1)).isTrue();
        assertThat(lobby.playerCount()).isZero();
    }

    private void startAndReveal() {
        game.start(List.of(BEES, CHESS), now);
        assertThat(round().phase()).isEqualTo("INTRO");
        advance(Game.INTRO_MS);
        assertThat(round().phase()).isEqualTo("REVEALING");
    }

    private void advance(long ms) {
        now += ms;
        game.tick(now);
    }

    private GameView.RoundView round() {
        return game.view(now).round();
    }

    private void settings(BuzzerMode buzzer, WrongAnswerRule rule, int rounds) {
        GameSettings d = GameSettings.defaults();
        game.updateSettings(new GameSettings(2, d.teamNaming(), buzzer, rule, rounds, 2500, 10, 3, 1, 0));
    }

    private static Puzzle puzzle(String id, String answer, List<String> accepted, int difficulty) {
        return new Puzzle(id, answer, accepted, difficulty, IntStream.rangeClosed(1, 20).mapToObj(i -> "w" + i).toList());
    }
}
