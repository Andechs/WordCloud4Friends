package app.wordcloud4friends;

import static org.assertj.core.api.Assertions.assertThat;

import app.wordcloud4friends.game.GameService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WordCloudApplicationTest {

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate rest;

    @Autowired
    ObjectMapper mapper;

    @Test
    void hostAndPlayerSeeTheSameLobby() throws Exception {
        var created = rest.postForObject("/api/games", null, GameService.CreatedGame.class);
        assertThat(created.code()).hasSize(5);
        assertThat(rest.getForEntity("/api/games/" + created.code() + "/qr.png", byte[].class).getBody()).isNotEmpty();

        BlockingQueue<JsonNode> hostInbox = new LinkedBlockingQueue<>();
        BlockingQueue<JsonNode> playerInbox = new LinkedBlockingQueue<>();
        WebSocketSession host = connect(hostInbox);
        host.sendMessage(json("{\"type\":\"host\",\"code\":\"%s\",\"token\":\"%s\"}", created.code(), created.hostToken()));
        assertThat(next(hostInbox, "welcome").path("role").asText()).isEqualTo("HOST");

        WebSocketSession player = connect(playerInbox);
        player.sendMessage(json("{\"type\":\"join\",\"code\":\"%s\",\"name\":\"Anna\",\"team\":1}", created.code()));
        String annaId = next(playerInbox, "welcome").path("playerId").asText();

        JsonNode team;
        do {
            team = next(hostInbox, "state").path("game").path("teams").get(1);
        } while (team.path("players").isEmpty());
        assertThat(team.path("captainId").asText()).isEqualTo(annaId);
        assertThat(team.path("name").asText()).isIn("Rot", "Blau", "Grün", "Gelb", "Orange", "Lila", "Pink", "Türkis", "Weiß", "Schwarz");

        // Spieler dürfen keine Einstellungen ändern
        player.sendMessage(json("{\"type\":\"settings\",\"settings\":{}}"));
        assertThat(next(playerInbox, "error").path("message").asText()).contains("Spielleiter");

        host.close();
        player.close();
    }

    /** Ohne Versionsnummer liefern Cloudflare und Browser nach einem Deployment noch stundenlang alte Skripte. */
    @ParameterizedTest
    @ValueSource(strings = {"index.html", "host.html", "join.html", "screen.html"})
    void scriptsAndStylesCarryTheBuildVersion(String page) {
        String html = rest.getForObject("/" + page, String.class);
        assertThat(html).containsPattern("src=\"js/common\\.js\\?v=\\d{14}\"");
        assertThat(html).doesNotContain("@asset.version@").doesNotContainPattern("\"(js|css)/[^\"?]+\"");
    }

    private WebSocketSession connect(BlockingQueue<JsonNode> inbox) throws Exception {
        return new StandardWebSocketClient().execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
                inbox.add(mapper.readTree(message.getPayload()));
            }
        }, null, URI.create("ws://localhost:" + port + "/ws")).get(5, TimeUnit.SECONDS);
    }

    private static TextMessage json(String template, Object... args) {
        return new TextMessage(template.formatted(args));
    }

    private static JsonNode next(BlockingQueue<JsonNode> inbox, String type) throws InterruptedException {
        while (true) {
            JsonNode msg = inbox.poll(5, TimeUnit.SECONDS);
            assertThat(msg).as("Nachricht vom Typ " + type).isNotNull();
            if (msg.path("type").asText().equals(type)) {
                return msg;
            }
        }
    }
}
