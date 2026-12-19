package app.wordcloud4friends.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import app.wordcloud4friends.puzzle.PuzzleRepository;
import org.junit.jupiter.api.Test;

class GameCancelTest {

    private final GameService service = new GameService(new PuzzleRepository(), 12);

    @Test
    void cancelledGameIsGoneAndCannotBeJoined() {
        String code = service.create().code();
        Game game = service.get(code);
        game.join("Anna", 0);

        service.cancel(game, System.currentTimeMillis());

        assertThat(service.find(code)).isEmpty();
        assertThatThrownBy(() -> service.get(code)).isInstanceOf(GameException.class);
    }

    @Test
    void cancellingTwiceIsHarmless() {
        Game game = service.get(service.create().code());
        service.cancel(game, 0);
        service.cancel(game, 0);
        assertThat(service.all()).isEmpty();
    }
}
