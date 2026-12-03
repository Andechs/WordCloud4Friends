package app.wordcloud4friends.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class GameTest {

    private final Game game = new Game("ABCDE", 20);

    @Test
    void firstPlayerOfATeamIsCaptain() {
        Player anna = game.join("Anna", 0);
        game.join("Ben", 0);
        Player carla = game.join("Carla", 1);

        assertThat(game.captain(0)).contains(anna);
        assertThat(game.captain(1)).contains(carla);
    }

    @Test
    void nextPlayerBecomesCaptainWhenCaptainLeaves() {
        Player anna = game.join("Anna", 0);
        Player ben = game.join("Ben", 0);

        game.leave(anna.id());

        assertThat(game.captain(0)).contains(ben);
    }

    @Test
    void captainNamingUsesCaptainName() {
        game.updateSettings(withNaming(TeamNaming.CAPTAIN));
        assertThat(game.teamName(0)).isEqualTo("Team 1");

        game.join("Anna", 0);
        assertThat(game.teamName(0)).isEqualTo("Team Anna");
    }

    @Test
    void namingSchemesProvideNames() {
        game.updateSettings(withNaming(TeamNaming.ICE_CREAM));
        assertThat(game.teamName(1)).isIn("Vanille", "Schokolade", "Erdbeere", "Stracciatella", "Pistazie",
                "Zitrone", "Haselnuss", "Mango", "Malaga", "Himbeere");
        assertThat(game.teamName(1)).isNotEqualTo(game.teamName(0));
        for (TeamNaming naming : TeamNaming.values()) {
            for (int t = 0; t < GameSettings.MAX_TEAMS; t++) {
                assertThat(naming.teamName(t, "X")).isNotBlank();
            }
        }
    }

    @Test
    void autoAssignFillsSmallestTeam() {
        game.join("Anna", 0);
        Player ben = game.join("Ben", null);
        assertThat(ben.team()).isEqualTo(1);
    }

    @Test
    void rejectsDuplicateAndEmptyNames() {
        game.join("Anna", 0);
        assertThatThrownBy(() -> game.join(" anna ", 1)).isInstanceOf(GameException.class);
        assertThatThrownBy(() -> game.join("   ", 1)).isInstanceOf(GameException.class);
        assertThatThrownBy(() -> game.join("x".repeat(21), 1)).isInstanceOf(GameException.class);
    }

    @Test
    void allowsAtMostHundredPlayers() {
        for (int i = 0; i < Game.MAX_PLAYERS; i++) {
            game.join("Spieler" + i, null);
        }
        assertThat(game.playerCount()).isEqualTo(100);
        assertThatThrownBy(() -> game.join("Nummer101", null)).hasMessageContaining("voll");
    }

    @Test
    void cannotRemoveTeamsThatStillHavePlayers() {
        game.join("Anna", 1);
        assertThatThrownBy(() -> game.updateSettings(withTeams(1))).isInstanceOf(GameException.class);
        assertThat(game.teamCount()).isEqualTo(2);
    }

    @Test
    void validatesSettings() {
        assertThatThrownBy(() -> game.updateSettings(withTeams(0))).isInstanceOf(GameException.class);
        assertThatThrownBy(() -> game.updateSettings(withTeams(11))).isInstanceOf(GameException.class);
        GameSettings d = GameSettings.defaults();
        assertThatThrownBy(() -> game.updateSettings(new GameSettings(2, d.teamNaming(), d.buzzerMode(),
                d.wrongAnswerRule(), 21, d.wordIntervalMs(), d.answerSeconds(), d.motionSpeed(), d.rotation(), d.vibration()))).isInstanceOf(GameException.class);
    }

    @Test
    void validatesAnimationSettings() {
        GameSettings d = GameSettings.defaults();
        assertThat(d.motionSpeed()).isEqualTo(5);
        assertThat(d.rotation()).isEqualTo(-1);
        assertThat(d.vibration()).isEqualTo(2);
        assertThat(d.wordIntervalMs()).isEqualTo(7000);
        assertThat(d.rounds()).isEqualTo(5);
        assertThatThrownBy(() -> game.updateSettings(animation(11, 0, 0))).hasMessageContaining("Bewegungstempo");
        assertThatThrownBy(() -> game.updateSettings(animation(3, 4, 0))).hasMessageContaining("Rotation");
        assertThatThrownBy(() -> game.updateSettings(animation(3, -4, 0))).hasMessageContaining("Rotation");
        assertThatThrownBy(() -> game.updateSettings(animation(3, 0, 4))).hasMessageContaining("Vibration");
        assertThatThrownBy(() -> game.updateSettings(animation(3, 0, -1))).hasMessageContaining("Vibration");

        game.updateSettings(animation(0, -3, 3));
        GameSettings s = game.view().settings();
        assertThat(s.motionSpeed()).isZero();
        assertThat(s.rotation()).isEqualTo(-3);
        assertThat(s.vibration()).isEqualTo(3);
    }

    private static GameSettings animation(int motion, int rotation, int vibration) {
        GameSettings d = GameSettings.defaults();
        return new GameSettings(2, d.teamNaming(), d.buzzerMode(), d.wrongAnswerRule(), 5, 2500, 10,
                motion, rotation, vibration);
    }

    @Test
    void captainOnlyBuzzerModeIsStored() {
        GameSettings d = GameSettings.defaults();
        game.updateSettings(new GameSettings(2, d.teamNaming(), BuzzerMode.CAPTAIN_ONLY,
                d.wrongAnswerRule(), d.rounds(), d.wordIntervalMs(), d.answerSeconds(), d.motionSpeed(), d.rotation(), d.vibration()));
        assertThat(game.view().settings().buzzerMode()).isEqualTo(BuzzerMode.CAPTAIN_ONLY);
    }

    private static GameSettings withNaming(TeamNaming naming) {
        GameSettings d = GameSettings.defaults();
        return new GameSettings(2, naming, d.buzzerMode(), d.wrongAnswerRule(),
                d.rounds(), d.wordIntervalMs(), d.answerSeconds(), d.motionSpeed(), d.rotation(), d.vibration());
    }

    private static GameSettings withTeams(int teams) {
        GameSettings d = GameSettings.defaults();
        return new GameSettings(teams, d.teamNaming(), d.buzzerMode(), d.wrongAnswerRule(),
                d.rounds(), d.wordIntervalMs(), d.answerSeconds(), d.motionSpeed(), d.rotation(), d.vibration());
    }
}
