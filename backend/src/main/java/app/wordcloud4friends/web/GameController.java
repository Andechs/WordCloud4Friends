package app.wordcloud4friends.web;

import app.wordcloud4friends.game.BuzzerMode;
import app.wordcloud4friends.game.GameException;
import app.wordcloud4friends.game.GameService;
import app.wordcloud4friends.game.GameSettings;
import app.wordcloud4friends.game.TeamAssignment;
import app.wordcloud4friends.game.TeamNaming;
import app.wordcloud4friends.game.WrongAnswerRule;
import app.wordcloud4friends.puzzle.PuzzleRepository;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api")
public class GameController {

    private final GameService games;
    private final PuzzleRepository puzzles;

    public GameController(GameService games, PuzzleRepository puzzles) {
        this.games = games;
        this.puzzles = puzzles;
    }

    /** Legt ein Spiel an. Wer das Host-Token hat, ist Spielleiter. */
    @PostMapping("/games")
    public GameService.CreatedGame create() {
        return games.create();
    }

    /** Für die Beitrittsseite: Gibt es das Spiel, und kann man noch beitreten? */
    @GetMapping("/games/{code}")
    public Map<String, Object> info(@PathVariable String code) {
        var game = games.get(code);
        var view = game.view();
        return Map.of("code", game.code(), "state", game.state(), "teams", view.teams(), "settings", view.settings(),
                "teamNamingLabel", view.settings().teamNaming().label());
    }

    /** QR-Code mit dem Beitrittslink, damit Spieler im Raum einfach mit dem Handy scannen. */
    @GetMapping(value = "/games/{code}/qr.png", produces = MediaType.IMAGE_PNG_VALUE)
    public byte[] qr(@PathVariable String code) throws WriterException, IOException {
        var game = games.get(code);
        String url = joinUrl(game.code());
        var matrix = new QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 400, 400, Map.of(EncodeHintType.MARGIN, 1));
        var out = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", out);
        return out.toByteArray();
    }

    @GetMapping("/games/{code}/join-url")
    public Map<String, String> joinUrlOf(@PathVariable String code) {
        return Map.of("url", joinUrl(games.get(code).code()));
    }

    /** Auswahlmöglichkeiten für die Spielleiterseite, damit die Texte nur im Backend gepflegt werden. */
    @GetMapping("/options")
    public Map<String, Object> options() {
        return Map.of(
                "defaults", GameSettings.defaults(),
                "maxTeams", GameSettings.MAX_TEAMS,
                "puzzleCount", puzzles.count(),
                "puzzlesPerDifficulty", puzzles.countByDifficulty(),
                "teamAssignment", Arrays.stream(TeamAssignment.values()).map(v -> option(v.name(), v.label())).toList(),
                "teamNaming", Arrays.stream(TeamNaming.values())
                        .map(v -> Map.<String, Object>of("value", v.name(), "label", v.label(), "maxTeams", v.maxTeams()))
                        .toList(),
                "buzzerMode", Arrays.stream(BuzzerMode.values()).map(v -> option(v.name(), v.label())).toList(),
                "wrongAnswerRule", Arrays.stream(WrongAnswerRule.values()).map(v -> option(v.name(), v.label())).toList());
    }

    @ExceptionHandler(GameException.class)
    public ResponseEntity<Map<String, String>> handle(GameException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
    }

    private static Map<String, String> option(String value, String label) {
        return Map.of("value", value, "label", label);
    }

    private static String joinUrl(String code) {
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/join.html").queryParam("code", code).toUriString();
    }

}
