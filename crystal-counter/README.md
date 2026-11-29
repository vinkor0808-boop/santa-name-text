# Crystal Counter

Client-seitige Fabric-Mod für Minecraft 1.21.11. Zählt, wie viele End Crystals jeder Spieler platziert hat, wie ein Totem-Pop-Counter, nur für Crystals.

## Anzeige
- `[N]` hinter dem Nametag des Spielers
- Liste oben links im HUD
- Chat-Nachricht, wenn ein Spieler stirbt: "X ist gestorben nach N Crystals." (sein Zähler wird danach zurückgesetzt)

## Befehle
| Befehl | Funktion |
|---|---|
| `/crystals` | Alle Counts im Chat anzeigen |
| `/crystals get <name>` | Count eines Spielers |
| `/crystals reset` | Alles zurücksetzen |
| `/crystals hud` | HUD-Liste an/aus |
| `/crystals nametag` | Anzeige am Nametag an/aus |
| `/crystals death` | Tod-Nachrichten an/aus |
| `/crystals self` | Eigene Crystals mitzählen an/aus |

## So wird gezählt
Der Server sagt dem Client nicht, wer einen Crystal platziert hat. Wenn ein Crystal auftaucht, schreibt die Mod ihn dem nächsten Spieler im Umkreis von 6,5 Blöcken zu, der End Crystals in der Main- oder Offhand hat. Im 1v1 ist das sehr genau. Stehen zwei Spieler direkt nebeneinander, kann ein Crystal ab und zu dem falschen zugeordnet werden.

## Installation
Braucht Fabric Loader und Fabric API. Die `.jar` aus dem neuesten Actions-Run (Artifacts) herunterladen und in `.minecraft/mods` legen.

## Selbst bauen
```
./gradlew build
```
Die Jar liegt danach in `build/libs/`.
