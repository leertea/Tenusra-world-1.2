# Tensura World (NeoForge 1.21.1)

Neuer Welttyp **"Tensura-Welt"**: 50.000 x 50.000 Blöcke große Karte des Tensura-Kontinents, drumherum Ozean.
Ab 20.000 Blöcken Abstand zum Kartenrand geht die normale Weltgenerierung los (800 Blöcke Übergang).
Spawn: Mitte des Jura-Waldes (Block 0,0).

## .jar über GitHub bauen
1. Neues Repository auf github.com anlegen und alle Dateien dieses Ordners hochladen (inkl. `.github`-Ordner!).
2. Reiter **Actions** -> "Build mod jar" läuft automatisch (oder "Run workflow").
3. Fertigen Lauf öffnen -> unten **Artifacts** -> `tensura_world-jar` herunterladen, ZIP entpacken, `tensura_world-1.0.0.jar` in den `mods`-Ordner.
4. Neue Welt -> Weltoptionen -> Welttyp **Tensura-Welt**.

Schlägt der Build fehl: Log kopieren und mir schicken. Passt die NeoForge-Version nicht, `neo_version` in `gradle.properties` ändern.

## Neu in Version 1.1
- Welt ist 704 Blöcke hoch (y -64 bis 639), Dwargon hat Berge bis ca. y 500.
- Mehr Hügel überall, Flüsse mit Wasser (keine trockenen Gräben mehr), keine Eisberge an falschen Küsten.
- Osten mehr Wälder, Westen etwas mehr Vanilla-Bäume, Wüste ohne Grünflächen.
- Orte (Liste und Karte: `LANDMARKS.md`, `landmarks_map.png`): Veldoras Höhle, 12 Zwergendörfer + Zwergenstadt Dwargon,
  Elfendorf (Sarion), Städte der westlichen Nationen und des östlichen Reichs, Eingang zu Ramiris Labyrinth (Eldorado-Insel).
- Das Labyrinth-Tor ist ein Bauwerk als Platzhalter. Das echte Tensura-Portal setzt du dort mit `/place structure <id>`.

## Anpassen
- Biome je Reich: `tools/gen_data.py` (erstes Biom = Hauptbiom), dann `python tools/gen_data.py`.
  Tensura-Biom-IDs sind geraten (`tensura:ancient_forest`, `barren_lands`, `miasmic_plains`, `desert_of_death`); fehlen sie, werden sie übersprungen.
- Karte/Küsten/Reiche: `tools/region_map.png` bearbeiten (exakte Farben behalten), dann `python tools/build_map.py`.
- Höhen je Reich: Tabelle `REGIONS` in `tools/build_map.py`.

## Neu in Version 1.2

- Grasrand an den Stränden weg (die ersten Meter vor der Küste sind jetzt Strand, nicht Ozean-Biom mit Gras).
- Küsten steigen schneller an, mit Klippen und Hügeln, plus kleine Unebenheiten gegen die 1-Block-Stufen.
- Flüsse laufen bis ins Meer und werden zur Mündung breiter und flacher.
- Regionsgrenzen und Biomgrenzen verlaufen weicher und verzahnt.
- Der Labyrinth-Baum der Tensura-Mod entsteht nur noch am Tor auf der Eldorado-Insel (dort ist ein Ancient-Forest-Fleck).
- Dwargon: drei Zwergenstädte (6 + 4 + 8 echte Tensura-Zwergendörfer) auf hohen Plateaus in den eingekreisten Bereichen.
- Im Log (`logs/latest.log`) stehen Zeilen mit `Tensura World:`; dort sieht man, welche Tensura-Strukturen gefunden wurden.
