# Die Skatordnung in Worten – wie `examples/skatordnung.json` sie abbildet

Dieses Dokument beschreibt **nur** das, was die Datei `examples/skatordnung.json` tatsächlich rechnet (Spielwert und Tischwertung). Es ist der Regeltext zur Definition
und dient als Gegenprobe: Wer den Text liest und die Datei liest, muss dasselbe verstehen. Das Kartenspiel selbst (Reizen, Stiche, Spitzen zählen) ist nicht Teil der
Rechnung; die Spieler tragen sein Ergebnis ein.

## Der Tisch

- 3 bis 5 Spieler. Eine **Spielliste** hat **12 × Spielerzahl** Spiele (3 Spieler: 36, 4: 48, 5: 60). Ohne Hausregeln endet der Tisch danach.
- Der Geber des Spiels mit dem 0-basierten Index *i* ist Spieler `i mod Spielerzahl` (er rotiert mit jedem Spiel).
- Ab 4 Spielern **sitzt der Geber aus**: Er spielt nicht mit und kann nicht Solist sein, bekommt aber die Gegenspielerpunkte bei verlorenem Spiel (siehe Wertung).

## Eingaben je Spiel

| Eingabe | Gilt für | Bedeutung |
|---|---|---|
| Spielart | – | Farbe, Grand oder Null. |
| Solist | alle | einer der mitspielenden Spieler. |
| Farbe (Karo/Herz/Pik/Kreuz) | Farbspiel | bestimmt den Grundwert 9 / 10 / 11 / 12. |
| Null-Variante | Null | Null / Hand / Ouvert / Ouvert Hand mit den Festwerten 23 / 35 / 46 / 59. |
| Spitzen + Spiel | Farbe, Grand | Zahl 2 bis 12: Anzahl der Spitzen ("mit n" oder "ohne n") plus 1 für das Spiel selbst. |
| Hand, Schneider, Schneider angesagt, Schwarz, Schwarz angesagt, Ouvert | Farbe, Grand | Ja/Nein. Angesagt und Ouvert zählen **nur mit Hand**. |
| Reizwert | alle | höchster gereizter Wert (0 bis 1023, Standard 18). |
| Ergebnis | alle | Gewonnen oder Verloren (das Ergebnis des Spiels in Augen/Stichen entscheidet der Tisch). |

## Spielwert

**Farbe und Grand** (gemeinsame Rechnung):

1. Grundwert: Karo 9, Herz 10, Pik 11, Kreuz 12, Grand 24.
2. Multiplikator = Spitzen+Spiel + 1 (Hand) + 1 (Schneider) + 1 (Schneider angesagt) + 1 (Schwarz) + 1 (Schwarz angesagt) + 1 (Ouvert) – jeder Zuschlag nur, wenn er zutrifft.
   Dabei gilt: **Schwarz schließt Schneider ein** (Schwarz ohne Schneider zählt Schneider mit); **Schneider angesagt** wirkt nur mit Hand, **Schwarz angesagt** nur mit Hand und schließt Schneider angesagt ein; **Ouvert** nur mit Hand.
3. Spielwert = Grundwert × Multiplikator.
4. **Überreizt:** Ist der Spielwert kleiner als der Reizwert, ist das Spiel überreizt. Es gilt als **verloren**, und der Spielwert ist das **kleinste Vielfache des Grundwerts, das mindestens der Reizwert ist** (`Grundwert × aufgerundet(Reizwert / Grundwert)`).

**Null:** Der Spielwert ist der Festwert der Variante (23 / 35 / 46 / 59). Er ist überreizt, wenn er kleiner als der Reizwert ist; dann gilt das Spiel als verloren, der Spielwert bleibt der Festwert.

Das Ergebnis erscheint in der Spielliste als **G** (gewonnen), **V** (verloren) oder **Ü** (überreizt).

## Wertung (Seeger / Seeger-Fabian)

**Auf dem Blatt** (laufend) steht je Spiel nur der Spielwert:

- **Solist, gewonnen:** `+ Spielwert`.
- **Solist, verloren (auch überreizt):** `− 2 × Spielwert`.
- Die anderen Spieler bekommen auf dem Blatt 0.

**In der Abrechnung** (einmal am Ende der Spielliste, vom Schreiber ausgerechnet):

- **Solist, gewonnen:** `+ 50` je gewonnenem Spiel.
- **Solist, verloren (auch überreizt):** `− 50` je verlorenem Spiel.
- **Bei verlorenem Spiel** bekommt **jeder andere** Spieler des Tischs – auch ein aussitzender Geber – **40** Punkte bei 3 Spielern (Seeger) bzw. **30** bei 4 oder 5 Spielern (Seeger-Fabian).

Der **Endstand** jedes Spielers ist die Summe der Blattpunkte aller Spiele plus seine Abrechnung. Alles, was auf Zwischenständen aufbaut (Schnapszahl, Bock-Auslöser, Trigger), liest nur das Blatt.

## Was bewusst fehlt

Kontra/Re, Bock, Ramsch, Jungfrau, Durchmarsch, Pflichtramsch und weitere Hausregeln gehören **nicht** zur Skatordnung. Sie stehen in anderen Definitionen (z. B. `examples/unser-tisch.json`),
und die App kennt sie nur, wenn eine geladene Definition sie beschreibt.

## Gegenprobe

`examples/skatordnung.vectors.json` enthält durchgerechnete Spiele. Jeder Vektor lässt sich mit diesem Text nachrechnen; [`rechenbeispiel.md`](rechenbeispiel.md) zeigt die Rechnung Schritt für Schritt.
