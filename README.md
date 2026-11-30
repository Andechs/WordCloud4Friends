# WordCloud4Friends

Multiplayer-Quizspiel im Browser für 1 bis 100 Spieler.

Begriffe mit einer gemeinsamen Eigenschaft erscheinen nach und nach in einer Wortwolke, ältere Wörter verblassen. Wer die Gemeinsamkeit erkannt hat, drückt den Buzzer: Die Wolke friert ein, und der Spieler hat 10 Sekunden für die Antwort. Punkte hängen vom Schwierigkeitsgrad und der Anzahl bereits eingeblendeter Wörter ab.

## Eckpunkte

- **Spielleiter:** „Neues Spiel erstellen“ auf dem Startbildschirm führt zur Spielleiterseite mit den Spielparametern (u. a. Anzahl Gruppen, Benennung nach Farben, Kapitänsnamen, Fabelwesen, Eissorten oder Bands).
- **Teams:** Der erste Spieler einer Gruppe wird Teamkapitän.
- **Spielmodi:** alle in einem Raum, alle übers Internet oder gemischt.
- **Technik:** Java / Spring Boot (Backend, WebSockets), Browser-Frontend.

## Starten

Voraussetzung: Java 21. Maven muss nicht installiert sein, der Maven-Wrapper lädt es selbst.

```
cd backend
mvnw.cmd spring-boot:run      (Windows)
./mvnw spring-boot:run        (Linux/macOS)
```

Dann im Browser http://localhost:8080 öffnen. Tests laufen mit `mvnw.cmd test`.

## Seiten

| Seite | Zweck |
|---|---|
| `/` | Startseite: „Neues Spiel erstellen“ oder mit Spielcode beitreten |
| `/host.html?code=…` | Spielleiterseite mit Spielparametern, QR-Code und Gruppenübersicht |
| `/join.html?code=…` | Beitreten mit Namen und Gruppenwahl (der erste Spieler einer Gruppe wird Kapitän) |
| `/screen.html?code=…` | Großbildschirm für TV oder Beamer, wenn Spieler im selben Raum sind |

Die Kommunikation läuft über einen WebSocket unter `/ws` (JSON-Nachrichten, siehe `GameSocketHandler`). Spiele liegen nur im Speicher und werden nach 12 Stunden aufgeräumt.

## Rätsel

`backend/src/main/resources/puzzles/puzzles-de.json` enthält die Prototyp-Rätsel (20 Gemeinsamkeiten mit je 20 Wörtern):

| Feld | Bedeutung |
|---|---|
| `id` | eindeutiger Schlüssel |
| `answer` | Lösung |
| `acceptedAnswers` | weitere gültige Antworten |
| `difficulty` | 1 = leicht, 2 = mittel, 3 = schwer |
| `words` | von vage (zuerst eingeblendet) nach eindeutig (zuletzt) sortiert |

Eine spätere Premium-Version soll Rätsel per KI erzeugen.
