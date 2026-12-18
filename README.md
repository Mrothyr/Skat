# Skat

Android-App zur Tischabrechnung beim Skat (3–5 Spieler). Spielwert wird live berechnet, Punkte werden nach einem Seeger- bzw. Seeger-Fabian-System (50 + Spielwert, Gegenspielerpunkte) verbucht.

Bedienung: siehe [ANLEITUNG.md](ANLEITUNG.md). Hinweise für Entwickler und KI-Agenten: [AGENTS.md](AGENTS.md).

## Funktionen

- 3, 4 oder 5 Spieler, frei benennbar
- Rundeneingabe per Bottom Sheet: Solist, Spieltyp (Farbe / Grand / Null inkl. Hand, Ouvert), Spitzen + Spiel, Ansagen, Reizwert, Ergebnis
- Live-Anzeige des Spielwerts inkl. „Überreizt!"-Warnung
- Punktetabelle mit Rundenwerten und Summenzeile
- Deutsch und Englisch, Theme folgt der gemeinsamen Forma-Konfiguration des Geräts
- Spielliste als A4-PDF (Downloads), Spalten „Spieler 1–N“; enthält maschinenlesbar `spielliste.xml` als Anhang und einen QR-Code mit den Rundendaten ([Format](docs/spielliste-xml.md))
- Kartengeber rotiert bei 4 und 5 Spielern und setzt aus

## Voraussetzungen

- JDK 17, Android SDK (compileSdk 37), Gerät/Emulator ab Android 12 (API 31)
- Geschwisterprojekt `Forma` unter `..\Forma` (Composite Build, liefert UI-Komponenten und Theme). Ohne dieses Verzeichnis schlägt der Build fehl; anderer Pfad per `-PformaDir=...`.

## Bauen und starten

```bash
./gradlew :app:assembleDebug   # APK bauen
./gradlew :app:installDebug    # auf verbundenem Gerät/Emulator installieren
./gradlew :app:testDebugUnitTest   # Unit-Tests (Spielwert, Wertung)
```

Unter Windows alternativ `gradlew.bat`.

## Technik

Kotlin, Jetpack Compose, Material 3 Expressive, ein Modul `:app` (`net.meekorah.skat`). Aufbau: `model/` → `logic/` (Spielwert, Wertung) → `viewmodel/` → `ui/`. Details in [AGENTS.md](AGENTS.md).

## Status

Funktionsfähiger Prototyp. Bekannte Lücken (kein Speichern, kein App-Icon u. a.) stehen in [AGENTS.md](AGENTS.md).
