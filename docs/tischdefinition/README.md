# Tischdefinition

Eine **Tischdefinition** ist eine JSON-Datei, die alles enthält, was die App für einen Tisch wissen muss: Eingaben, Spielarten, Wertformeln, Zustand, Auslöser, Pflichten, Texte.
Die App kennt keine Hausregel beim Namen; auch die offizielle Skatordnung ist eine solche Datei. Dieses Verzeichnis enthält die komplette Dokumentation.

| Datei | Inhalt | Für wen |
|---|---|---|
| [`spec.md`](spec.md) | **Spezifikation:** Dateiaufbau, Ausdruckssprache, Bausteine, Auswertungsreihenfolge, Eindeutigkeit, Spielprotokoll, QR, Grenzen | Parser-/Engine-Entwickler, KI |
| [`schema.json`](schema.json) | JSON Schema (Struktur; Ausdrücke prüft der Lader) | Werkzeuge, Validierung |
| [`schreiben.md`](schreiben.md) | Leitfaden: Regeltext → Definition, Definition → Regeltext, Musterkatalog, Fehlerliste, KI-Vorlage | Autoren, KI |
| [`skatregeln.md`](skatregeln.md) | Die offizielle Skatordnung in Worten, so wie `skatordnung.json` sie rechnet | alle |
| [`rechenbeispiel.md`](rechenbeispiel.md) | Spiele Schritt für Schritt von Hand ausgewertet | alle |
| [`examples/skatordnung.json`](examples/skatordnung.json) | Skatordnung als Definition (Standard der App) | Vorlage |
| [`examples/unser-tisch.json`](examples/unser-tisch.json) | Hausregeln: Kontra/Re, Bock, Ramsch usw. | Beispiel |
| [`examples/heil-satanas.json`](examples/heil-satanas.json) | Kleine Hausregel: Vorzeichen invertieren bei ±666 | Beispiel |
| `examples/*.vectors.json` | von Hand nachgerechnete Testvektoren | Konformitätstest |

**Lesereihenfolge:** `skatregeln.md` → `rechenbeispiel.md` → `spec.md` → `schreiben.md`.

**Status:** Entwurf, noch ohne Implementierung. Eine Definitionsdatei ist eigenständig; die in ein PDF eingebettete Datei muss einem anderen konformen Parser erlauben, den Tisch nachzurechnen (Spec Abschnitt 12).
Hilfsmittel für die Prüfung: `python -m jsonschema`-Validierung gegen `schema.json` und die Vektoren (bis zur Engine von Hand).
