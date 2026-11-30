package app.wordcloud4friends.game;

/** Fachlicher Fehler, dessen Meldung direkt dem Spieler angezeigt werden kann. */
public class GameException extends RuntimeException {

    public GameException(String message) {
        super(message);
    }
}
