package app.wordcloud4friends.web;

import app.wordcloud4friends.game.GameService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Taktgeber: blendet Wörter ein, beendet Antwortzeiten und wechselt Runden. */
@Component
public class GameTicker {

    private final GameService games;
    private final GameSocketHandler sockets;

    public GameTicker(GameService games, GameSocketHandler sockets) {
        this.games = games;
        this.sockets = sockets;
    }

    @Scheduled(fixedRate = 100)
    void tick() {
        long now = System.currentTimeMillis();
        for (var game : games.all()) {
            if (game.tick(now)) {
                sockets.broadcast(game);
            }
        }
    }
}
