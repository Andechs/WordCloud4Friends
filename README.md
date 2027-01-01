# WordCloud4Friends

Multiplayer-Quizspiel im Browser für 1 bis 100 Spieler.

Begriffe mit einer gemeinsamen Eigenschaft erscheinen nach und nach in einer Wortwolke, ältere Wörter verblassen. Wer die Gemeinsamkeit erkannt hat, drückt den Buzzer: Die Wolke friert ein, und der Spieler hat 10 Sekunden für die Antwort. Punkte hängen vom Schwierigkeitsgrad und der Anzahl bereits eingeblendeter Wörter ab.

## Eckpunkte

- **Spielleiter:** „Neues Spiel erstellen“ auf dem Startbildschirm führt zur Spielleiterseite mit den Spielparametern (u. a. Anzahl Gruppen, Benennung nach Farben, Kapitänsnamen, Fabelwesen, Eissorten, Bands, Automarken, Urlaubszielen, Elektrogeräten oder, bei höchstens 4 Teams, Harry-Potter-Häusern). Farben, Eissorten und Harry-Potter-Häuser haben feste Teamfarben (z. B. Gryffindor rot, Pistazie grün); weitere Schemata bekommen sie über die Farbliste in `TeamNaming`.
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
6. Die Lösung bleibt stehen, bis der Spielleiter auf „Runde beendet, nächste Runde starten“ klickt; eine neue Runde startet nie automatisch.
7. Nach der letzten Runde gibt es den Endstand.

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

Die Rätsel werden in `puzzles/puzzles-de.json` (Repo-Wurzel) gepflegt. Nur diese Datei wird erweitert, auch von der
täglichen Rätsel-Aufgabe, und per `deploy\deploy-puzzles.ps1` auf den Server kopiert. Jedes Rätsel hat 20 Wörter:

| Feld | Bedeutung |
|---|---|
| `id` | eindeutiger Schlüssel |
| `answer` | Lösung |
| `acceptedAnswers` | weitere gültige Antworten |
| `difficulty` | 1 = leicht, 2 = mittel, 3 = schwer, 4 = sehr schwer, 5 = extrem schwer |
| `words` | von vage (zuerst eingeblendet) nach eindeutig (zuletzt) sortiert |

### Rätsel außerhalb der JAR

Der Server liest bevorzugt `wordcloud.puzzles.file`, standardmäßig `puzzles/puzzles-de.json` neben der JAR-Datei,
auf dem Server also `/opt/wordcloud4friends/puzzles/puzzles-de.json`. Lokal mit `mvnw spring-boot:run` wird direkt
`puzzles/puzzles-de.json` aus dem Repo verwendet.

`backend/src/main/resources/puzzles/puzzles-de.json` ist nur noch ein eingefrorener Notfall-Stand (250 Rätsel vom
2026-12-12), der in die JAR gepackt und nicht mehr erweitert wird. `PuzzleRepositoryTest` prüft beide Dateien und
stellt sicher, dass die gepflegte Datei alle Rätsel des Notfall-Stands enthält.

- Fehlt die externe Datei, gelten die mitgelieferten Rätsel aus der JAR.
- Die Datei wird alle 30 Sekunden auf Änderungen geprüft und **ohne Neustart** neu geladen. Laufende Spiele
  behalten ihre Rätsel, neue Spiele bekommen die neuen.
- Ist die Datei fehlerhaft (kein gültiges JSON, Stufe außerhalb 1–5, doppelte `id`, fehlende Lösung oder Wörter),
  wird sie ignoriert, die bisherigen Rätsel bleiben aktiv und im Log (`journalctl -u wordcloud4friends`) steht
  eine Warnung. Jedes erfolgreiche Laden wird mit Anzahl je Stufe protokolliert.

Nur die Rätsel aktualisieren (ohne neue JAR), vom PC aus dem Repo-Wurzelverzeichnis:

```powershell
powershell -File deploy\deploy-puzzles.ps1
```

Das Skript kopiert die Datei per `scp` nach `/tmp` und legt sie per `ssh` mit Besitzer `wordcloud` atomar in
`/opt/wordcloud4friends/puzzles/` ab. Ein JAR-Deploy ändert an den Rätseln nichts; neue Rätsel kommen nur über
dieses Skript auf den Server.

Eine spätere Premium-Version soll Rätsel per KI erzeugen.

## Skripte und Browser-Cache

JS- und CSS-Dateien werden in den HTML-Seiten mit `?v=@asset.version@` eingebunden. Maven ersetzt den Platzhalter beim Bauen durch die Build-Zeit, damit Cloudflare und Browser nach einem Deployment sofort die neuen Dateien laden. Neue Skripte bitte genauso einbinden.

## Sound

Während die Wörter erscheinen, läuft Hintergrundmusik. Pro Rätsel wird zufällig ein Loop gewählt (nie derselbe wie im vorigen Rätsel) und die ganze Runde über wiederholt. Beim Buzzern blendet die Musik aus; geht die Runde nach einer falschen Antwort weiter, setzt derselbe Loop wieder ein. Während die Lösung einer Runde und der Endstand zu sehen sind, läuft ein eigener Ergebnis-Loop (`SOUND_FILES.result`). In der Kopfzeile jeder Spielansicht gibt es einen Ton-Knopf und einen Lautstärkeregler, die Einstellung merkt sich jedes Gerät. Der Ton ist auf dem Großbildschirm und bei den Spielern anfangs an, auf der Seite der Spielleitung aus; an/aus wird je Seite getrennt gespeichert. Browser spielen Ton erst nach einem Klick oder Tastendruck ab; bis dahin blinkt der Knopf „Ton an?“.

Die Dateien liegen unter `backend/src/main/resources/static/sounds/` und werden in `static/js/sound.js` (`SOUND_FILES`) eingetragen:

- `sounds/music/` Hintergrund-Loops und der Ergebnis-Loop
- `sounds/fx/` Effekte: `buzzer` ist belegt (`buzzer-alarm.mp3`), vorbereitet sind außerdem `correct`, `wrong`, `unsolved` und `final` (Endabrechnung). Datei ablegen und den Pfad in `SOUND_FILES.fx` statt `null` eintragen, dann spielen sie automatisch an der passenden Stelle.

### Quellen

Alle Sounds stammen von [Pixabay](https://pixabay.com) und stehen unter der [Pixabay-Inhaltslizenz](https://pixabay.com/service/license-summary/) (kostenlos nutzbar, keine Namensnennung nötig).

| Datei | Original auf Pixabay |
|---|---|
| `clock-ticking.mp3` | dragon-studio: „Slow Cinematic Clock Ticking“ (357979) |
| `dreamtime-loop.mp3` | deejaycoxknot: „Dreamtime Loop 120“ (435578) |
| `epic-cinematic-result.mp3` | alexzavesa: „Epic Cinematic Loop 26s“ (601009), Ergebnis-Loop |
| `fx/buzzer-alarm.mp3` | freesound_community: „Sci-Fi Facility Alarm Loop“ (96113), Buzzer-Effekt |
| `heartbeat-loop.mp3` | yarzur_ofc: „SFX6 Horror Suspense Hiding Heartbeat Loop“ (323052) |

## Spielprotokoll

Jedes gestartete Spiel wird als JSON Lines (ein Ereignis pro Zeile) protokolliert, standardmäßig in
`logs/games.jsonl` neben der JAR-Datei (auf dem Server `/opt/wordcloud4friends/logs/games.jsonl`).
Einstellbar über `wordcloud.game-log.file` und `wordcloud.game-log.enabled`.

Ereignisse: `game_started` (Einstellungen, Teams mit Kapitän und Spielern), `round_started`,
`buzz`, `wrong_answer`, `round_ended` (Ergebnis, Punkte, Zwischenstand), `game_finished` (Grund, Dauer,
Rangliste, Sieger). Eingegebene Antworten, Lösungen und Rätsel-IDs werden nicht protokolliert. Jede Zeile hat `ts` (UTC), `local` (Europe/Berlin), `gameId`, `code` und `event`.
