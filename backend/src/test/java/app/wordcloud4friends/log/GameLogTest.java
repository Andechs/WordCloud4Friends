package app.wordcloud4friends.log;

import static org.assertj.core.api.Assertions.assertThat;

import app.wordcloud4friends.game.Game;
import app.wordcloud4friends.game.GameService;
import app.wordcloud4friends.game.GameSettings;
import app.wordcloud4friends.puzzle.PuzzleRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GameLogTest {

    @TempDir
    Path dir;

    @Test
    void writesOneJsonLinePerEvent() throws Exception {
        Path file = dir.resolve("sub/games.jsonl");
        GameLog log = new GameLog(file, true, Clock.fixed(Instant.parse("2026-12-11T07:30:00Z"), ZoneOffset.UTC));
        GameService service = new GameService(new PuzzleRepository(), 12, log);
        Game game = service.get(service.create().code());
        game.join("Anna", 0);
        game.join("Ben", 1);
        service.start(game, 0);
        game.finish(5_000);

        List<String> lines = Files.readAllLines(file);
        assertThat(lines).hasSize(3);
        ObjectMapper mapper = new ObjectMapper();
        JsonNode first = mapper.readTree(lines.get(0));
        assertThat(first.path("event").asText()).isEqualTo("game_started");
        assertThat(first.path("ts").asText()).isEqualTo("2026-12-11T07:30:00Z");
        assertThat(first.path("local").asText()).isEqualTo("2026-12-11T08:30");
        assertThat(first.path("code").asText()).isEqualTo(game.code());
        assertThat(first.path("gameId").asText()).isEqualTo(game.id());
        assertThat(first.path("settings").path("rounds").asInt()).isEqualTo(GameSettings.defaults().rounds());
        assertThat(first.path("settings").path("buzzerMode").asText()).isEqualTo("ALL_PLAYERS");
        assertThat(first.path("teams").get(1).path("players").get(0).asText()).isEqualTo("Ben");
        JsonNode last = mapper.readTree(lines.get(2));
        assertThat(last.path("event").asText()).isEqualTo("game_finished");
        assertThat(last.path("durationSeconds").asInt()).isEqualTo(5);
    }

    @Test
    void disabledLogWritesNothing() {
        Path file = dir.resolve("games.jsonl");
        GameLog log = new GameLog(file, false, Clock.systemUTC());
        GameService service = new GameService(new PuzzleRepository(), 12, log);
        Game game = service.get(service.create().code());
        game.join("Anna", 0);
        game.join("Ben", 1);
        service.start(game, 0);
        assertThat(file).doesNotExist();
    }
}
