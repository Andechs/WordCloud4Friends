package app.wordcloud4friends.game;

import java.util.Map;

/**
 * Empfängt Spielereignisse (Start, Runden, Buzzer, Antworten, Ende), z. B. für das Spielprotokoll.
 * Wird unter der Sperre des Spiels aufgerufen und sollte deshalb schnell sein und keine Ausnahmen werfen.
 */
@FunctionalInterface
public interface GameEventListener {

    GameEventListener NONE = (game, event, data) -> {
    };

    /**
     * @param event Art des Ereignisses, z. B. {@code game_started}
     * @param data Einzelheiten; Reihenfolge bleibt erhalten
     */
    void onEvent(Game game, String event, Map<String, Object> data);
}
