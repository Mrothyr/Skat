# Rechenbeispiele – ein Spiel Schritt für Schritt (Stift und Papier)

Diese Beispiele zeigen, wie man eine Definition **ohne Code** auswertet, genau in der Reihenfolge von [`spec.md`](spec.md) Abschnitt 9. Die ersten Zahlen stammen aus den
Testvektoren (`examples/*.vectors.json`); die Beispiele A, B und E sind Zusatzrechnungen zur Illustration.

## Das Verfahren (Rechenblatt)

Pro Tisch führen: je Spieler den **Stand**; je Zustand (`state`) den Inhalt (Warteschlange: Liste; `windows`: Liste von Blöcken *(von Spiel … bis Spiel …, Faktor)*; `counter`: Zahl).

Pro Spiel, mit `n` = Nummer des Spiels (1, 2, 3 …):

1. **Prüfen.** Ist die Spielart wählbar (`availableWhen`)? Ist eine Pflicht offen (Warteschlange einer `obligations` nicht leer) und `allowed` falsch? Ist eine `validation` verletzt? Dann ist die Eingabe ungültig.
2. **Felder.** Für jedes Feld den wirksamen Wert aufschreiben: eingegeben, wenn das Feld für die Spielart gilt (`appliesTo`) und aktiv ist (`enabledWhen`), sonst der Standardwert (Schalter aus / Zahl `min` / erste Option / niemand).
3. **Rechengrößen.** `base` der Spielart, dann ihre `derived`-Einträge von oben nach unten (bei `extends` ohne eigenes `derived` die des Vorgängers).
4. **Wert.** `value` ausrechnen, dann mit jedem zutreffenden Modifikator multiplizieren (von oben nach unten). Dann `lost`, `outcome`.
5. **Wertung.** Für jeden `scoring`-Eintrag (der Spielart, sonst der globale): gilt `when`? Dann jedem Spieler in `who` den `delta` gutschreiben. Einträge ohne `into` (oder `sheet`) gehen **aufs Blatt** und aktualisieren die Stände;
   Einträge mit `into: settlement` gehen **nur in die Abrechnung** (eine zweite Zahl je Spieler, getrennt vom Stand). Trigger, Pflichten und Schnapszahlen sehen **nur die Stände auf dem Blatt**.
6. **Pflicht abhaken.** Ist eine Warteschlange einer Pflicht nicht leer: den ersten Eintrag streichen.
7. **Trigger** (`afterScore`, dann `afterTotals`), jeweils von oben nach unten. Je Trigger zuerst **alle** Bedingungen und Argumente mit dem Stand *vor* diesem Trigger ausrechnen, dann erst die Aktionen ausführen.
8. **Ende?** Nach dem `sheet.games`-ten Spiel: nur weiterspielen, wenn `continueWhile` wahr ist.
9. **Abrechnung (einmal, nach dem letzten Spiel).** Je Spieler die Abrechnungspunkte aller Spiele addieren und zum Stand auf dem Blatt zählen: **Endstand = Blattsumme + Abrechnung**. Das entspricht dem Papier:
   Der Schreiber trägt während des Spiels nur die Spielwerte ein und rechnet die Gewinn-/Verlustpunkte (+50, −50, 40/30) erst am Ende aus.

## A. Skatordnung: Farbspiel mit Hand und Schneider (4 Spieler)

Definition: `skatordnung.json`. Spiel 1 (Index 0, Geber = Spieler 0, sitzt aus). Eingaben: Spielart `farbspiel`, Solist 2, Farbe Pik, Spitzen+Spiel 2, Hand, Schneider, Ergebnis gewonnen, Reizwert 18 (Standard).

| Schritt | Rechnung | Ergebnis |
|---|---|---|
| Felder | Rest Standard: `schneiderAngesagt` usw. aus | – |
| `base` | `suit.base` (Pik) | 11 |
| derived | `schneiderEff` = Schneider ∨ Schwarz = wahr; `schneiderAnsEff` = Hand ∧ (…) = falsch; `schwarzAnsEff`, `ouvertEff` falsch | – |
| | `mult` = 2 + 1 (Hand) + 1 (schneiderEff) + 0 + 0 + 0 + 0 | 4 |
| | `raw` = 11 × 4; `ueberreizt` = 44 < 18 | 44; falsch |
| `value` | nicht überreizt → `raw` | **44** |
| `lost` | `result != 'won' ∨ ueberreizt` | falsch |
| Wertung `soloist` (Blatt) | `who` = {2}, `lost ? -2 * value : value` | Spieler 2: +44 |
| Wertung `soloistBonus` (Abrechnung) | `who` = {2}, `lost ? -50 : 50` | Spieler 2: +50 |
| Wertung `opponents` (Abrechnung) | `when lost` falsch → entfällt | 0 |

Ergebnis: Blatt-Deltas `[0, 0, 44, 0]`, Abrechnung `[0, 0, 50, 0]`, `outcome` = G.

## B. Skatordnung: überreizt (4 Spieler)

Vektor "Überreizt". Farbe Karo, Solist 1, Spitzen+Spiel 2, Reizwert 20, Ergebnis gewonnen.

- `base` 9, `mult` 2, `raw` 18, `ueberreizt` = 18 < 20 = **wahr**.
- `value` = `base × ceilDiv(reizwert, base)` = 9 × ceilDiv(20, 9) = 9 × 3 = **27**.
- `lost` = wahr (überreizt). `soloist` (Blatt): −2 × 27 = **−54**. `soloistBonus` (Abrechnung): **−50**. `opponents` (Abrechnung; alle außer Solist, also auch der aussitzende Geber 0): je **+30** (4 Spieler).
- Blatt-Deltas `[0, -54, 0, 0]`, Abrechnung `[30, -50, 30, 30]`, `outcome` = Ü.

## C. Unser Tisch: Kontra → Bock → Ramsch (3 Spieler)

Definition: `unser-tisch.json`. Drei Spiele; Stand zu Beginn `[0, 0, 0]`, keine Bock-Blöcke, Pflichtschlange leer.

**Spiel 1** – Farbe Kreuz, Solist 0, Spitzen+Spiel 2, Kontra, Ergebnis verloren.

1. Prüfen: keine Pflicht offen, keine Prüfung verletzt.
2. `base` 12, `mult` 2, `raw` 24 (nicht überreizt, Reizwert 18). `value` vor Modifikatoren 24.
3. Modifikatoren: `kontra` (gilt: Gruppe `standard`, Feld Kontra wahr) × 2 → 48; `re` (Kontra ∧ Re = falsch) entfällt; `bock` (`bock.active` falsch) entfällt. **`value` = 48**, `lost` = wahr.
4. Wertung: Blatt: Solist −2 × 48 = **−96**. Abrechnung: Solist −50, Gegenspieler je +40. Stände auf dem Blatt `[-96, 0, 0]`.
5. Pflicht: Schlange leer, nichts zu streichen.
6. Trigger `afterScore`: `kontraBock`: `(kontra ∧ lost) ∨ …` = wahr → `bock.add(3, 2)`: Start = max(1 + 1, –) = **2**, Länge 3 → Spiele 2, 3, 4 mit Faktor 2. Die übrigen Trigger sind falsch (kein Durchmarsch, Ergebnis nicht "geteilt", Spiel 1 ≠ 35).
7. Trigger `afterTotals`, `schnapszahl` je Spieler: −96 (Ziffern 9, 6), 0, 0 – keine Schnapszahl. (Die Abrechnungspunkte zählen hier nicht.)

Zustand: `bock = [(Spiel 2–4, ×2)]`.

**Spiel 2** – Farbe Kreuz, Solist 1, Spitzen+Spiel 2, gewonnen. `raw` 24; Modifikator `bock` gilt (Spiel 2 liegt in 2–4): 24 × 2 = **48**. Blatt: Solist **+48**, Abrechnung +50. Stände `[-96, 48, 0]`. Keine Trigger. (Schnapszahl: 48 hat verschiedene Ziffern.)

**Spiel 3** – Ramsch, Verlierer {Spieler 2}, Augen 45, keine Jungfrau, kein Durchmarsch.

1. Prüfen: Validierung `ramschVerlierer`: ein Verlierer gewählt – gültig.
2. `value` = `augen × (jungfrau ? 2 : 1)` = 45. Modifikatoren: `kontra`/`re` gelten nur für Gruppe `standard`, entfallen; `bock` (Spiel 3 in 2–4) × 2 → **90**. `lost` ist für Ramsch nicht definiert, also falsch.
3. Wertung (die des Ramsch, nicht die globale): `verlierer` (`who` = {2}, `when` kein Durchmarsch): −2 × 90 = **−180**; `durchmarsch`: `who` leer. Blatt-Deltas `[0, 0, -180]`, Stände `[-96, 48, -180]`.
4. Trigger: `geteilterArschRamsch` braucht mehr als einen Verlierer – falsch. Schnapszahl: −180 hat verschiedene Ziffern.

Ergebnis (wie im Vektor): Blatt `[-96,0,0]`, `[0,48,0]`, `[0,0,-180]`; Abrechnung `[-50,40,40]`, `[0,50,0]`, `[0,0,0]`; Werte 48, 48, 90.

**Abrechnung nach dem letzten Spiel:** Blatt `[-96, 48, -180]` + Abrechnung `[-50, 90, 40]` = **Endstand `[-146, 138, -140]`**.

## D. Unser Tisch: Schnapszahl → Pflichtramsch (3 Spieler)

**Spiel 1** – Farbe Pik, Solist 1, Spitzen+Spiel 2, Hand, gewonnen. `base` 11, `mult` = 2 + 1 = 3, `value` = **33**, Solist auf dem Blatt +33 (die +50 stehen in der Abrechnung). Stände `[0, 33, 0]`.

Trigger `afterTotals`, `schnapszahl` für Spieler 1: Stand 33 ≠ Stand vorher 0 **und** `digitsEqual(33, 2)` (beide Ziffern 3) → `pflicht.push('Schnapszahl', 1)`. Für Spieler 0 und 2 hat sich der Stand nicht geändert, das Trigger-`when` ist falsch.

Zustand: `pflicht = [("Schnapszahl", Spieler 1)]`. Die Pflicht `pflichtramsch` zeigt: "Pflichtramsch: Schnapszahl *Name von Spieler 2*".

**Spiel 2** – nun darf nur Ramsch oder Grand Hand eingetragen werden (`allowed`). Eingabe: Ramsch, Verlierer {0}, Augen 0 → Spielwert 0, Deltas `[0, 0, 0]`. Schritt 5 streicht den Eintrag; die Schlange ist leer, es geht normal weiter.

## E. Heil Satanas (Illustration, 3 Spieler)

Definition: `heil-satanas.json`. Stände auf dem Blatt vor dem Spiel `[639, 10, -80]`. Farbe Karo, Solist 0, Spitzen+Spiel 2, Hand, gewonnen: `value` = 9 × 3 = 27, Solist auf dem Blatt +27 → Stände `[666, 10, -80]`.

Trigger `afterScore` `heilSatanas`, Schnappschuss mit `total = [666, 10, -80]` und `totalBefore = [639, 10, -80]`: `any(q, abs(total[q]) == 666 ∧ total[q] ≠ totalBefore[q])` ist für `q = 0` wahr. Dann gilt für **jeden** Spieler `p`: `adjust(p, -2 × total[p], 'Heil Satanas')`:

| Spieler | Stand | Zuschlag | neuer Stand |
|---|---|---|---|
| 0 | 666 | −1332 | **−666** |
| 1 | 10 | −20 | −10 |
| 2 | −80 | +160 | 80 |

Die Blatt-Deltas des Spiels enthalten die Zuschläge: `[27 − 1332, −20, +160]` = `[-1305, -20, 160]`. Die Abrechnungspunkte (+50 für den Solisten) werden nicht negiert; sie kommen erst am Ende dazu. (Hätte die Definition zusätzlich eine Schnapszahl-Regel in `afterTotals`, sähe sie den Stand −666.)
