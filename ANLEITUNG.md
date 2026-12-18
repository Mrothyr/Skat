# Anleitung

## 1. Spiel einrichten

1. App öffnen: Startbildschirm „Skat-Tischabrechnung".
2. **Spieleranzahl** wählen: 3, 4 oder 5.
3. **Spielernamen** eintragen. Leere Namen werden zu „Spieler N".
4. **Spiel starten** tippen.

## 2. Runde eintragen

Auf dem Tisch-Bildschirm das **+** unten rechts tippen. Es öffnet sich das Eingabeblatt „Runde N".

| Feld | Bedeutung |
|---|---|
| **Solist** | Wer hat gespielt. Bei 4/5 Spielern fehlt der Kartengeber in der Auswahl. |
| **Spieltyp** | Farbe, Grand oder Null. |
| **Farbe** | Nur bei Farbspiel: Karo (9), Herz (10), Pik (11), Kreuz (12). |
| **Null-Variante** | Nur bei Null: Null (23), Hand (35), Ouvert (46), O.Hand (59). |
| **Spitzen + Spiel** | Faktor 2–6 (mit/ohne Buben plus 1 für das Spiel). Nur Farbe/Grand. |
| **Ansagen** | Hand, Schneider, Schwarz, jeweils +1. „Schneider angesagt", „Schwarz angesagt" und „Ouvert" sind nur mit **Hand** wählbar. Nur Farbe/Grand. |
| **Reizwert** | Höchstes gereiztes Gebot (Standard 18). |
| **Ergebnis** | Gewonnen oder Verloren. |

Unten zeigt **Spielwert** den berechneten Wert live an. Rot mit „Überreizt!" heißt: Spielwert liegt unter dem Reizwert, der Solist verliert automatisch.

Mit **Runde eintragen** bestätigen.

## 3. Wertung (Seeger-Fabian)

- Gewonnen: Solist **+50 + Spielwert**.
- Verloren oder überreizt: Solist **−50 − 2 × Spielwert**.
- Verloren: jeder andere Spieler am Tisch (auch der aussetzende Geber) bekommt **+40** bei 3 Spielern bzw. **+30** bei 4 und 5 Spielern gutgeschrieben.
- Gewonnen: alle anderen 0.

Bei Überreizen gilt als Spielwert das kleinste Vielfache des Grundwerts (Karo 9, Herz 10, Pik 11, Kreuz 12, Grand 24), das mindestens dem Reizwert entspricht.

Beispiel: Kreuz (12), Spitzen+Spiel 3, Hand, gewonnen → 12 × (3 + 1) = 48, Wertung **+98**.

Regeln im Eingabeblatt: Schwarz schließt Schneider ein. „Angesagt" und Ouvert gehen nur mit Hand; wird Hand ausgeschaltet, fallen sie weg.

## 4. Tabelle lesen

- Eine Zeile pro Runde, eine Spalte pro Spieler. Grün: Plus, rot: Minus, „·": keine Änderung.
- Die Zeile **Σ** unten zeigt die Gesamtpunkte.
- Bei vielen Spielern die Tabelle seitlich wischen.

## 5. Spielliste als PDF

Oben rechts das PDF-Symbol tippen. Die Spielliste (A4, eine Seite) wird in **Downloads** gespeichert und direkt geöffnet. Sie enthält alle Runden, Summen sowie Gewonnen/Verloren je Spieler. Im PDF steckt zusätzlich die Datei `spielliste.xml` als Anhang (in Acrobat o. ä. unter „Anhänge“), und oben rechts ein QR-Code mit den Rundendaten, damit auch Ausdrucke eingelesen werden können. Die Spalten heißen vorerst „Spieler 1“ bis „Spieler N“, eingegebene Namen werden nicht übernommen.

## 6. Zurück zur Einrichtung

Pfeil oben links oder die Zurück-Geste öffnet eine Rückfrage. Mit „Zurück" gelangst du zur Einrichtung; ein neues Spiel löscht den alten Stand.

## 7. Grenzen

- Maximal **12 Spiele pro Spieler** (3 Spieler: 36, 4: 48, 5: 60), danach verschwindet das **+**.
- Runden lassen sich **nicht ändern oder löschen**. Fehleingabe: Spiel neu starten.
- Der Spielstand wird **nicht gespeichert**. App-Neustart setzt alles zurück.
