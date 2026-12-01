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

## Spielablauf

1. Der Spielleiter startet das Spiel, sobald mindestens ein Spieler da ist.
2. Jede Runde beginnt mit einer kurzen Ansage, dann erscheinen die Wörter im eingestellten Takt. Neue Wörter fliegen groß ein, ältere werden kleiner und verblassen (nie unter 10 % Deckkraft). Auf der Spielleiterseite lassen sich Bewegung (0–10), Rotation (−3 bis +3, Vorzeichen = Richtung) und Vibration (0 keine, 1 Zittern, 2 Pulsieren, 3 mit dem Alter stärker werdendes Zittern) einstellen; ältere Wörter bewegen und drehen sich schneller (Tempo auf der Spielleiterseite einstellbar, 0 = still).
3. Wer buzzert, friert die Wolke für alle ein und hat die eingestellte Antwortzeit (Standard 10 Sekunden).
4. Richtig: Das Team bekommt Punkte (leicht 100, mittel 150, schwer 200, anteilig weniger, je mehr Wörter schon zu sehen waren). Falsch oder zu langsam: Das Team ist für die Runde gesperrt, die Wolke läuft für die anderen weiter (optional mit 50 Minuspunkten).
5. Die Antwortprüfung ist tolerant (Groß-/Kleinschreibung, Umlaute, Artikel, kleine Tippfehler). Der Spielleiter sieht die Lösung und kann eine falsch gewertete Antwort per Klick doch als richtig zählen.
6. Nach der letzten Runde gibt es den Endstand.

Spieler, die die Seite neu laden oder kurz die Verbindung verlieren, werden automatisch wieder angemeldet.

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
