package app.wordcloud4friends.game;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ScoringTest {

    @Test
    void fewerWordsAndHarderPuzzlesGiveMorePoints() {
        assertThat(Scoring.points(1, 1, 20)).isEqualTo(100);
        assertThat(Scoring.points(3, 1, 20)).isEqualTo(200);
        assertThat(Scoring.points(4, 1, 20)).isEqualTo(250);
        assertThat(Scoring.points(5, 1, 20)).isEqualTo(400);
        assertThat(Scoring.points(2, 11, 20)).isEqualTo(80);
        assertThat(Scoring.points(1, 20, 20)).isEqualTo(10);
        assertThat(Scoring.points(3, 5, 20)).isGreaterThan(Scoring.points(3, 6, 20));
    }
}
