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
