# Spielliste: maschinenlesbare Daten

Jede exportierte Spielliste (PDF) enthält die Daten zweimal:

1. als **Dateianhang** `spielliste.xml` (ISO 32000 Embedded File, `AFRelationship=Data`, Eintrag im `/AF`-Array des Katalogs, wie bei PDF/A-3 / ZUGFeRD). Das PDF erhebt **keinen** Anspruch auf PDF/A-3-Konformität.
2. als **QR-Code** oben rechts auf der Seite (nur Eingabedaten, kompakt; für Ausdrucke).

## XML

Namespace `urn:meekorah:skat:spielliste:1`, Attribut `version="1"` am Wurzelelement. Änderungen am Format erhöhen die Version.

```xml
<spielliste xmlns="urn:meekorah:skat:spielliste:1" version="1"
            scoring="seeger|seeger-fabian" created="2026-01-01T12:00:00Z" playerCount="4">
  <players>
    <player id="1" total="146" won="3" lost="1"/>
  </players>
  <rounds>
    <round number="1" soloist="1" game="FARBSPIEL" suit="KREUZ" factor="3"
           hand="true" schneider="false" schneiderAnnounced="false"
           schwarz="false" schwarzAnnounced="false" ouvert="false"
           bid="36" won="true" overbid="false" gameValue="48">
      <score player="1">98</score>
      <score player="2">0</score>
    </round>
  </rounds>
</spielliste>
```

- `game`: `FARBSPIEL`, `GRAND`, `NULL`, `NULL_HAND`, `NULL_OUVERT`, `NULL_OUVERT_HAND`. `suit` nur bei Farbspiel (`KARO|HERZ|PIK|KREUZ`), `factor` (Spitzen + Spiel) nur bei Farbe/Grand.
- `score`: Wertungsdelta des Spielers in dieser Runde (Seeger bzw. Seeger-Fabian).
- Spieler sind nur durch `id` (1..N) identifiziert; Namen werden nicht exportiert.

## QR-Payload (Version 1)

Byte-Modus, ISO-8859-1, Fehlerkorrektur L. Nur Eingaben, Spielwerte und Punkte werden vom Leser mit denselben Regeln neu berechnet.

| Bytes | Inhalt |
|---|---|
| 0 | `S` (0x53) |
| 1 | Formatversion (1) |
| 2 | Spieleranzahl |
| 3 | Rundenanzahl |
| ab 4 | je Runde 28 Bit, MSB zuerst: Solist (3) · Spieltyp-Ordinal (3) · Farb-Ordinal (2) · Faktor−2 (3) · Flags (6: Hand=1, Schneider=2, Schneider angesagt=4, Schwarz=8, Schwarz angesagt=16, Ouvert=32) · gewonnen (1) · Reizwert (10, max. 1023) |

Maximal 60 Runden → 214 Bytes.

Code: `export/SpiellisteXml.kt`, `export/SpiellisteQr.kt`, `pdf/PdfAttachment.kt` (PDFBox-Android).
