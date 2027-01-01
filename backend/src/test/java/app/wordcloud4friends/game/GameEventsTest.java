package app.wordcloud4friends.game;

import static org.assertj.core.api.Assertions.assertThat;

import app.wordcloud4friends.puzzle.Puzzle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class GameEventsTest {

    record Event(String type, Map<String, Object> data) {
    }

    private final List<Event> events = new ArrayList<>();
    private final Game game = new Game("ABCDE", 20);
    private long now = 0;

    @Test
    void logsWholeGameWithSettingsTeamsRoundsAndResult() {
        game.setEventListener((g, type, data) -> events.add(new Event(type, data)));
        Player anna = game.join("Anna", 0);
        game.join("Ben", 0);
        Player carla = game.join("Carla", 1);
        GameSettings d = GameSettings.defaults();
        game.updateSettings(new GameSettings(2, d.teamNaming(), BuzzerMode.ALL_PLAYERS, WrongAnswerRule.LOCK_TEAM, 2,
                2500, 10, 3, 1, 0));
        game.start(List.of(puzzle("bienen", "Bienen"), puzzle("schach", "Schach")), now);
        advance(Game.INTRO_MS);
        advance(2500);

        game.buzz(carla.id(), now);
        game.answer(carla.id(), "Honig", now);
        game.buzz(anna.id(), now);
        game.answer(anna.id(), "Bienen", now);
        game.skipRound(now);
        advance(Game.INTRO_MS);
        game.skipRound(now); // ungelöst
        game.skipRound(now); // Ende

        assertThat(events).extracting(Event::type).containsExactly("game_started", "round_started", "buzz",
                "wrong_answer", "buzz", "round_ended", "round_started", "round_ended", "game_finished");

        Map<String, Object> started = events.get(0).data();
        assertThat(started.get("settings")).isEqualTo(game.settings());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> teams = (List<Map<String, Object>>) started.get("teams");
        assertThat(teams).hasSize(2);
        assertThat(teams.get(0)).containsEntry("captain", "Anna").containsEntry("players", List.of("Anna", "Ben"));
        assertThat(teams.get(1)).containsEntry("players", List.of("Carla"));

        assertThat(events.get(3).data()).containsEntry("player", "Carla").containsEntry("timeout", false);
        Map<String, Object> solved = events.get(5).data();
        assertThat(solved).containsEntry("outcome", "correct_answer").containsEntry("player", "Anna")
                .containsEntry("wordsShown", 2).containsEntry("teamIndex", 0);
        assertThat(events.get(7).data()).containsEntry("outcome", "skipped_by_host").containsEntry("points", 0);

        assertThat(events.toString()).doesNotContainIgnoringCase("Honig").doesNotContainIgnoringCase("Bienen")
                .doesNotContainIgnoringCase("Schach");

        Map<String, Object> finished = events.get(8).data();
        assertThat(finished).containsEntry("reason", "completed").containsEntry("roundsPlayed", 2)
                .containsEntry("winners", List.of(game.teamName(0)));
    }

    @Test
    void hostEndingAndTimeoutAreLogged() {
        game.setEventListener((g, type, data) -> events.add(new Event(type, data)));
        Player anna = game.join("Anna", 0);
        oneTeamOneRound();
        game.start(List.of(puzzle("bienen", "Bienen"), puzzle("schach", "Schach")), now);
        advance(Game.INTRO_MS);
        game.buzz(anna.id(), now);
        advance(60_000);
        game.finish(now);

        assertThat(events.get(3).type()).isEqualTo("wrong_answer");
        assertThat(events.get(3).data()).containsEntry("timeout", true);
        Event last = events.get(events.size() - 1);
        assertThat(last.type()).isEqualTo("game_finished");
        assertThat(last.data()).containsEntry("reason", "ended_by_host").containsEntry("roundsPlayed", 1);
    }

    @Test
    void brokenListenerDoesNotBreakTheGame() {
        game.setEventListener((g, type, data) -> {
            throw new IllegalStateException("kaputt");
        });
        game.join("Anna", 0);
        oneTeamOneRound();
        game.start(List.of(puzzle("bienen", "Bienen")), now);
        assertThat(game.state()).isEqualTo(GameState.RUNNING);
    }

    private void oneTeamOneRound() {
        GameSettings d = GameSettings.defaults();
        game.updateSettings(new GameSettings(1, d.teamNaming(), BuzzerMode.ALL_PLAYERS, WrongAnswerRule.LOCK_TEAM, 1,
                2500, 10, 3, 1, 0));
    }

    private void advance(long ms) {
        now += ms;
        game.tick(now);
    }

    private static Puzzle puzzle(String id, String answer) {
        return new Puzzle(id, answer, List.of(), 1, IntStream.rangeClosed(1, 20).mapToObj(i -> "w" + i).toList());
    }
}
