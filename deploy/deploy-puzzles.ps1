# Kopiert die Rätsel-Datei aus dem Repo auf den VPS. Der Server übernimmt sie innerhalb von 30 Sekunden
# ohne Neustart (fehlerhafte Dateien werden ignoriert, dann bleiben die bisherigen Rätsel aktiv).
# Aufruf aus dem Repo-Wurzelverzeichnis:  powershell -File deploy\deploy-puzzles.ps1
param(
    [string]$Server = "administrator@85.190.113.143",
    [string]$Source = "backend/src/main/resources/puzzles/puzzles-de.json"
)
$ErrorActionPreference = "Stop"
$target = "/opt/wordcloud4friends/puzzles"

scp $Source "${Server}:/tmp/puzzles-de.json"
if ($LASTEXITCODE -ne 0) { throw "scp fehlgeschlagen" }

# Erst als .new ablegen und dann umbenennen, damit der Server nie eine halb geschriebene Datei liest.
ssh $Server "sudo install -d -o wordcloud -g wordcloud -m 755 $target && sudo install -o wordcloud -g wordcloud -m 644 /tmp/puzzles-de.json $target/puzzles-de.json.new && sudo mv $target/puzzles-de.json.new $target/puzzles-de.json && rm /tmp/puzzles-de.json && ls -l $target"
if ($LASTEXITCODE -ne 0) { throw "ssh fehlgeschlagen" }
Write-Host "Rätsel kopiert. Kontrolle nach ~30 s: ssh $Server 'journalctl -u wordcloud4friends -n 20 | grep -i rätsel'"
