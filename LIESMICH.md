# Dorfwirtschaft (Fabric, Minecraft 1.21.11)

## Stand
- Wirtschaftskern: kompiliert und getestet (`CoreTest`).
- Minecraft-Anbindung und Oberflächen: Namen gegen die Yarn-Mappings 1.21.11 abgeglichen,
  aber **noch nicht kompiliert und nicht im Spiel getestet**.
- Eine JAR liegt nicht bei; sie entsteht beim ersten Build (Internet nötig).

## JAR bauen
Variante A (lokal): JDK 21 installieren, dann im Projektordner
`gradlew.bat build` (Windows) bzw. `./gradlew build` (Linux/macOS).
Ergebnis: `build/libs/dorfwirtschaft-1.0.0.jar` (nicht die `-sources`-Datei verwenden).

Variante B (ohne Java am PC): Projekt in ein GitHub-Repository hochladen (inkl. Ordner `.github`),
unter "Actions" den Lauf "build" öffnen, Artefakt `dorfwirtschaft-jar` herunterladen.

## Installation
Fabric Loader für 1.21.11 installieren; Fabric API und die Mod-JAR in `mods/` legen.
Im Multiplayer brauchen **Server und alle Spieler** die Mod.

## Spielen
- Steuertruhe: 8 Bretter/Smaragd um eine Truhe (oben Mitte Smaragd). Briefkasten: Fass über Eichenzaun.
- Radius 100 Blöcke. Ab dem nächsten Morgen: Produktion, Handel, Ausgaben, Steuern, Bericht.
- Jeder Bewohner hat ein virtuelles Konto. Beim ersten Erfassen erhält er einmalig 10-30 Smaragde
  Startkapital; danach entsteht kein neues Geld. Beträge haben Nachkommastellen (Brot ca. 0,40).
- Wer nicht zahlen kann, macht Rückstände; die Reserve leistet Nothilfe.
- Besitzer/Operator: an der Truhe Geld entnehmen und Anteile in 5er-Schritten ändern. Jeder kann spenden.
- Beim Abbau der Truhe fallen ganze Smaragde aus den vier Konten heraus.
- Befehle (Operator): `/dorfwirtschaft tag [n]` simuliert Tage, `/dorfwirtschaft name <Name>` benennt das Dorf.
- Konfiguration: `config/dorfwirtschaft.json` (Radius, Steuer, Anteile, Startkapital, `recipientName`).

## Grenzen
- Der Handel ist eine Buchhaltung: Dorfbewohner laufen nicht sichtbar zueinander,
  Vanilla-Handel mit Spielern bleibt unverändert.
- Wirtschaft läuft nur, solange der Chunk der Steuertruhe geladen ist.

## Abnahmetest im Spiel
| Nr. | Schritt | Erwartet | Im Kern getestet |
|---|---|---|---|
|1|Truhe und Bewohner setzen, `/dorfwirtschaft tag`|1 Sm. Steuer|ja|
|2|Bewohner über 100 Blöcke entfernen|keine Steuer, Austrag nach 2 Tagen|ja (Regel)|
|3|Einen Tag abwarten|nur ein Einzug|ja|
|4|Zweite Truhe daneben|Bewohner nur in einer|ja|
|5|Reiter "Verteilung"|Summe stimmt|ja|
|6|Reiter "Buchungen"|Käufe sichtbar|ja|
|7|Reiter "Statistik"|Preise ändern sich|ja|
|8|Briefkasten setzen, neuer Tag|Fahne, Ton, Brief|ja (Bericht)|
|9|Server neu starten|Daten vorhanden|ja (Serialisierung)|
|10|Zwei Spieler öffnen Truhe|gleiche Daten|**nein**|
