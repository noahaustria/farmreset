---German---
FarmReset - Paper 1.21.11
=========================

BAUEN (Windows, JDK 21 + Gradle installiert):
  1. ZIP entpacken
  2. build.bat doppelklicken  (oder:  gradle build)
  3. Fertige Datei: build\libs\FarmReset.jar
  4. JAR in den plugins-Ordner legen, Server starten.

FUNKTION:
  - Jeden Freitag 12:00 Uhr (Europe/Berlin): Spieler werden gekickt, Farmwelt wird
    geschlossen, geloescht, neu generiert und wieder geoeffnet.
  - /resetfarm  -> nur OPs, setzt sofort zurueck.
  - Bossbar: "Farmwelt wird in X Tagen / Stunden / Minuten zurueckgesetzt".
  - Alles (Weltname, Seed, Zeit, Texte, Kick-Umfang) in plugins/FarmReset/config.yml.

WICHTIG:
  - Die Farmwelt darf NICHT die Hauptwelt (level-name) sein.
  - Nicht zusammen mit Multiverse o.ae. fuer dieselbe Welt verwenden.
---English---

FarmReset - Paper 1.21.11
=========================

BUILDING (Windows, JDK 21 + Gradle installed):
  1. Unzip the file.
  2. Double-click `build.bat` (or run: `gradle build`).
  3. Resulting file: `build\libs\FarmReset.jar`
  4. Place the JAR file into the `plugins` folder and start the server.

FUNCTIONALITY:
  - Every Friday at 12:00 PM (Europe/Berlin time): Players are kicked, and the "farm world" (resource world) is closed, deleted, regenerated, and reopened.
  - `/resetfarm` -> For OPs only; triggers an immediate reset.
  - Boss bar: Displays "Farm world will be reset in X days / hours / minutes."
  - All settings (world name, seed, time, messages, scope of player kicks) can be configured in `plugins/FarmReset/config.yml`.

IMPORTANT:
  - The farm world must NOT be the main world (defined by `level-name` in `server.properties`).
  - Do not use this in conjunction with Multiverse (or similar plugins) for the same world.
