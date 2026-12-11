package app.wordcloud4friends.log;

import app.wordcloud4friends.game.Game;
import app.wordcloud4friends.game.GameEventListener;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.system.ApplicationHome;
import org.springframework.stereotype.Component;

/**
 * Spielprotokoll: schreibt jedes Spielereignis als eine JSON-Zeile (JSON Lines) in eine Datei, damit sich die
 * Spiele später auswerten lassen. Jede Zeile hat {@code ts} (UTC), {@code local} (Ortszeit Europe/Berlin),
 * {@code gameId}, {@code code}, {@code event} und die Einzelheiten des Ereignisses.
 *
 * <p>Ein relativer Pfad in {@code wordcloud.game-log.file} gilt relativ zum Verzeichnis der JAR-Datei
 * (auf dem Server /opt/wordcloud4friends). Fehler beim Schreiben werden nur gemeldet, das Spiel läuft weiter.
 */
@Component
public class GameLog implements GameEventListener {

    private static final Logger log = LoggerFactory.getLogger(GameLog.class);
    private static final ZoneId LOCAL_ZONE = ZoneId.of("Europe/Berlin");

    private final Path file;
    private final boolean enabled;
    private final ObjectMapper mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final Clock clock;
    private boolean warned;

    @Autowired
    public GameLog(@Value("${wordcloud.game-log.file:logs/games.jsonl}") String file,
            @Value("${wordcloud.game-log.enabled:true}") boolean enabled) {
        this(resolve(file), enabled, Clock.systemUTC());
    }

    public GameLog(Path file, boolean enabled, Clock clock) {
        this.file = file;
        this.enabled = enabled;
        this.clock = clock;
        if (enabled) {
            log.info("Spielprotokoll: {}", file);
        }
    }

    public Path file() {
        return file;
    }

    @Override
    public synchronized void onEvent(Game game, String event, Map<String, Object> data) {
        if (!enabled) {
            return;
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("ts", now.toString());
        line.put("local", now.atZone(LOCAL_ZONE).toLocalDateTime().toString());
        line.put("gameId", game.id());
        line.put("code", game.code());
        line.put("event", event);
        line.putAll(data);
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, mapper.writeValueAsString(line) + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND, StandardOpenOption.WRITE);
            warned = false;
        } catch (IOException | RuntimeException e) {
            if (!warned) {
                log.warn("Spielprotokoll {} kann nicht geschrieben werden: {}", file, e.toString());
                warned = true;
            }
        }
    }

    private static Path resolve(String file) {
        Path path = Path.of(file);
        if (path.isAbsolute()) {
            return path;
        }
        return new ApplicationHome(GameLog.class).getDir().toPath().resolve(path).normalize();
    }
}
