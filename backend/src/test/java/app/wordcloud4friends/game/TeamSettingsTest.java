package app.wordcloud4friends.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.wordcloud4friends.puzzle.Puzzle;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class TeamSettingsTest {

    private final Game game = new Game("ABCDE", new int[] {0, 20}, new Random(42));

    private void teams(int min, int max, TeamAssignment assignment) {
        game.updateSettings(game.settings().withTeams(min, max, assignment));
    }

    private static List<Puzzle> puzzles() {
        return IntStream.range(0, 20)
                .mapToObj(i -> new Puzzle("p" + i, "Lösung" + i, List.of(), 1, List.of("a", "b", "c")))
                .toList();
    }

    @Test
    void startsWithMinimumTeamCount() {
        teams(3, 6, TeamAssignment.CHOOSE);
        assertThat(game.teamCount()).isEqualTo(3);
        assertThat(game.view().teams()).hasSize(3);
    }

    @Test
    void validatesMinAndMax() {
        GameSettings s = game.settings();
        assertThatThrownBy(() -> game.updateSettings(s.withTeams(0, 4, TeamAssignment.CHOOSE))).isInstanceOf(GameException.class);
        assertThatThrownBy(() -> game.updateSettings(s.withTeams(2, 11, TeamAssignment.CHOOSE))).isInstanceOf(GameException.class);
        assertThatThrownBy(() -> game.updateSettings(s.withTeams(5, 4, TeamAssignment.CHOOSE))).isInstanceOf(GameException.class);
        game.updateSettings(s.withTeams(10, 10, TeamAssignment.AUTO));
        assertThat(game.teamCount()).isEqualTo(10);
    }

    @Test
    void playerCanFoundNewTeamUpToMaximum() {
        teams(1, 2, TeamAssignment.CHOOSE);
        assertThat(game.teamCount()).isEqualTo(1);
        Player anna = game.join("Anna", 1);
        assertThat(anna.team()).isEqualTo(1);
        assertThat(game.teamCount()).isEqualTo(2);
        assertThatThrownBy(() -> game.join("Ben", 2)).hasMessageContaining("Mehr als 2 Teams");
    }

    @Test
    void autoAssignmentIgnoresWishesAndBalances() {
        teams(2, 3, TeamAssignment.AUTO);
        List<Player> ps = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ps.add(game.join("S" + i, 0));
        }
        // erst beide Pflichtteams, dann ein drittes, sobald alle zwei Spieler haben, dann reihum
        assertThat(ps.stream().map(Player::team).toList()).containsExactly(0, 1, 0, 1, 2, 2, 0, 1, 2);
        assertThat(game.teamCount()).isEqualTo(3);
        assertThatThrownBy(() -> game.switchTeam(ps.get(0).id(), 1)).hasMessageContaining("automatisch");
    }

    @Test
    void autoAssignmentRebalancesAtStartAfterPlayersLeft() {
        teams(2, 2, TeamAssignment.AUTO);
        Player a = game.join("A", null);
        Player b = game.join("B", null);
        Player c = game.join("C", null);
        Player d = game.join("D", null);
        Player e = game.join("E", null);
        game.leave(b.id());
        game.leave(d.id());
        assertThat(List.of(a.team(), c.team(), e.team())).containsExactly(0, 0, 0);

        game.start(puzzles(), 0);

        assertThat(List.of(a.team(), c.team(), e.team())).containsExactly(0, 0, 1);
    }

    @Test
    void startNeedsMinimumNumberOfOccupiedTeams() {
        teams(2, 4, TeamAssignment.CHOOSE);
        game.join("Anna", 0);
        assertThatThrownBy(() -> game.start(puzzles(), 0)).hasMessageContaining("mindestens 2 Teams");
        game.join("Ben", 1);
        game.start(puzzles(), 0);
        assertThat(game.state()).isEqualTo(GameState.RUNNING);
    }

    @Test
    void emptyTeamsAreDroppedAtStartAndKeepTheirNames() {
        teams(1, 4, TeamAssignment.CHOOSE);
        game.join("Anna", 0);
        Player ben = game.join("Ben", 1);
        Player carla = game.join("Carla", 2);
        game.switchTeam(game.join("Dora", 3).id(), 0);
        game.switchTeam(ben.id(), 0);
        String carlasTeam = game.teamName(2);

        game.start(puzzles(), 0);

        assertThat(game.teamCount()).isEqualTo(2);
        assertThat(carla.team()).isEqualTo(1);
        assertThat(game.teamName(1)).isEqualTo(carlasTeam);
    }

    @Test
    void cannotLowerMaximumBelowOccupiedTeam() {
        teams(3, 4, TeamAssignment.CHOOSE);
        game.join("Anna", 2);
        assertThatThrownBy(() -> game.updateSettings(game.settings().withTeams(1, 2, TeamAssignment.CHOOSE)))
                .hasMessageContaining("hat noch Spieler");
    }

    @Test
    void namesAreDrawnRandomlyButColorsMatchColorNames() {
        Set<String> firstTwo = new HashSet<>();
        for (int seed = 0; seed < 30; seed++) {
            Game g = new Game("X", new int[] {0, 20}, new Random(seed));
            List<String> names = g.view().teams().stream().map(GameView.TeamView::name).toList();
            firstTwo.add(String.join("/", names));
            g.view().teams().forEach(t -> {
                int slot = List.of("Rot", "Blau", "Grün", "Gelb", "Orange", "Lila", "Pink", "Türkis", "Weiß", "Schwarz")
                        .indexOf(t.name());
                assertThat(t.color()).isEqualTo(TeamNaming.TEAM_COLORS.get(slot));
            });
        }
        assertThat(firstTwo).hasSizeGreaterThan(5);
    }

    @Test
    void captainSchemeIsNotShuffled() {
        game.updateSettings(game.settings().withNaming(TeamNaming.CAPTAIN));
        assertThat(game.teamName(0)).isEqualTo("Team 1");
        assertThat(game.teamName(1)).isEqualTo("Team 2");
    }

    @Test
    void newSchemesHaveAtLeastTenDistinctNames() {
        for (TeamNaming n : List.of(TeamNaming.CAR_BRANDS, TeamNaming.DESTINATIONS, TeamNaming.APPLIANCES)) {
            assertThat(n.size()).isGreaterThanOrEqualTo(GameSettings.MAX_TEAMS);
            game.updateSettings(game.settings().withNaming(n).withTeams(10, 10, TeamAssignment.CHOOSE));
            Set<String> names = new HashSet<>();
            for (int t = 0; t < 10; t++) {
                names.add(game.teamName(t));
            }
            assertThat(names).hasSize(10);
            game.updateSettings(game.settings().withTeams(2, 4, TeamAssignment.CHOOSE));
        }
    }

    @Test
    void hogwartsHousesOnlyForUpToFourTeamsWithFixedColors() {
        assertThat(TeamNaming.HOGWARTS.maxTeams()).isEqualTo(4);
        teams(4, 4, TeamAssignment.CHOOSE);
        Map<String, String> houseColors = Map.of("Gryffindor", "#d32f2f", "Slytherin", "#2e9d57",
                "Ravenclaw", "#4a7fd6", "Hufflepuff", "#f2c12e");
        for (int seed = 0; seed < 20; seed++) {
            Game g = new Game("X", new int[] {0, 20}, new Random(seed));
            g.updateSettings(g.settings().withTeams(4, 4, TeamAssignment.CHOOSE).withNaming(TeamNaming.HOGWARTS));
            List<GameView.TeamView> view = g.view().teams();
            assertThat(view).extracting(GameView.TeamView::name).containsExactlyInAnyOrderElementsOf(houseColors.keySet());
            view.forEach(t -> assertThat(t.color()).isEqualTo(houseColors.get(t.name())));
        }
        teams(2, 5, TeamAssignment.CHOOSE);
        assertThatThrownBy(() -> game.updateSettings(game.settings().withNaming(TeamNaming.HOGWARTS)))
                .isInstanceOf(GameException.class).hasMessageContaining("höchstens 4 Teams");
        game.updateSettings(game.settings().withTeams(2, 4, TeamAssignment.CHOOSE).withNaming(TeamNaming.HOGWARTS));
        assertThatThrownBy(() -> teams(2, 5, TeamAssignment.CHOOSE)).isInstanceOf(GameException.class);
    }

    @Test
    void iceCreamTeamsHaveTheirFlavourColor() {
        for (int seed = 0; seed < 20; seed++) {
            Game g = new Game("X", new int[] {0, 20}, new Random(seed));
            g.updateSettings(g.settings().withTeams(10, 10, TeamAssignment.CHOOSE).withNaming(TeamNaming.ICE_CREAM));
            g.view().teams().forEach(t -> {
                switch (t.name()) {
                    case "Pistazie" -> assertThat(t.color()).isEqualTo("#93c572");
                    case "Schokolade" -> assertThat(t.color()).isEqualTo("#a0643c");
                    case "Zitrone" -> assertThat(t.color()).isEqualTo("#fff35c");
                    default -> { }
                }
            });
            assertThat(g.view().teams()).extracting(GameView.TeamView::color).doesNotHaveDuplicates();
        }
    }

    @Test
    void schemesWithoutFixedColorsUseTeamNumber() {
        game.updateSettings(game.settings().withNaming(TeamNaming.BANDS));
        assertThat(game.view().teams().get(0).color()).isEqualTo(TeamNaming.TEAM_COLORS.get(0));
        assertThat(game.view().teams().get(1).color()).isEqualTo(TeamNaming.TEAM_COLORS.get(1));
    }

    @Test
    void settingsDeserializeFromHostJson() throws Exception {
        String json = """
                {"minTeams":2,"maxTeams":5,"teamAssignment":"AUTO","teamNaming":"CAR_BRANDS",
                 "buzzerMode":"ALL_PLAYERS","wrongAnswerRule":"LOCK_TEAM","rounds":5,"wordIntervalMs":7000,
                 "answerSeconds":10,"motionSpeed":5,"rotation":-1,"vibration":2,"minDifficulty":1,"maxDifficulty":4}""";
        GameSettings s = new ObjectMapper().readValue(json, GameSettings.class);
        assertThat(s.minTeams()).isEqualTo(2);
        assertThat(s.maxTeams()).isEqualTo(5);
        assertThat(s.teamAssignment()).isEqualTo(TeamAssignment.AUTO);
        assertThat(s.teamNaming()).isEqualTo(TeamNaming.CAR_BRANDS);
    }
}
