# Tischdefinitionen schreiben und lesen

Leitfaden für Menschen und KI. Er beantwortet zwei Fragen:

1. **Regeltext → Definition:** Wie übersetze ich eine in Worten formulierte Tischregel in eine Definitionsdatei?
2. **Definition → Regeltext:** Wie formuliere ich aus einer Definitionsdatei die Regeln in natürlicher Sprache?

Referenz ist [`spec.md`](spec.md); formale Struktur: [`schema.json`](schema.json). Beispiele: [`examples/`](examples). Ein Rechenbeispiel steht in [`rechenbeispiel.md`](rechenbeispiel.md),
die Skatordnung in Worten in [`skatregeln.md`](skatregeln.md).

## 1. Regeltext → Definition

**Vorgehen**

1. **Basis kopieren.** Eine Definition ist eigenständig (kein `extends` zwischen Dateien): `examples/skatordnung.json` als Ausgangspunkt kopieren, `id`, `version`, `name`, `description` ändern. Die Skatordnung bleibt als Kopie darin.
2. **Regeln einzeln zerlegen.** Jede Hausregel in kleinste Aussagen schneiden: *Wann* greift sie (Bedingung)? *Was* ändert sie (Wert, Wertung, Zustand, Pflicht)? *Wie lange* wirkt sie (nur dieses Spiel, die nächsten n Spiele, bis etwas passiert)?
3. **Je Aussage einen Baustein wählen** (Musterkatalog, Abschnitt 2). Neue Eingaben als `fields`, neue Spielarten als `gameTypes`, Faktoren als `modifiers`, Punkte als `scoring`, Gedächtnis als `state`, Folgen als `triggers`/`obligations`.
4. **Jedem Baustein ein `description`** in Worten geben (die Regel, nicht die Formel) und `name`/`label` auf Deutsch und Englisch.
5. **Prüfen.** (a) Gegen `schema.json` validieren. (b) Für jede Regel ein bis zwei Spiele von Hand nach [`rechenbeispiel.md`](rechenbeispiel.md) rechnen und als Testvektor festhalten (`<id>.vectors.json`, Format siehe `examples/*.vectors.json`).
   (c) Die Vektoren der Skatordnung müssen weiterhin bestehen, wenn die Hausregel sie nicht absichtlich ändert.
6. **Unklare Regeln zurückfragen**, nicht raten: Gilt Kontra auch bei Null? Zählen negative Stände als Schnapszahl? Beginnt der Bock mit dem nächsten Spiel? Jede Antwort wird zu einem Vektor.

**Grundsatz:** Namen und Wirkung stehen in der Datei. Eine Regel, die sich nicht aus dem Vokabular (Spec Abschnitt 1) bauen lässt, ist nicht ausdrückbar; sagen, dass sie fehlt, statt sie zu umgehen.

## 2. Musterkatalog

| Regel in Worten | Baustein | Skizze (Auszug aus den Beispielen) |
|---|---|---|
| "Spielwert verdoppelt sich, wenn …" | `modifiers` | `{ "id":"kontra", "name":{…}, "when":"kontra", "factor":"2" }` |
| "… nur für Spielart/Gruppe X" | `modifiers[].appliesTo` | `"appliesTo": "gameType.group == 'standard'"` |
| "… wenn jedes N-te Spiel" | `modifiers[].when` mit `gameNo` | `"when": "gameNo % 5 == 0"` (Beispiel, nicht in den Dateien) |
| "Spieler X bekommt/verliert Punkte, wenn …" | `scoring` | `{ "who":"except(all, soloist)", "when":"lost", "delta":"playerCount <= 3 ? 40 : 30", "into":"settlement" }` |
| "Das wird erst am Ende des Blatts abgerechnet" (nicht im Zwischenstand sichtbar, auch nicht für Schnapszahl & Co.) | `scoring` mit `"into": "settlement"` | `+50`/`−50`/40/30 der Skatordnung; ohne `into` bucht ein Eintrag auf das Blatt |
| "Neue Spielart (Name, eigene Rechnung)" | `gameTypes` mit `value`, `lost`, `scoring` | `ramsch`: `value = augen × …`, eigene `scoring` |
| "Variante einer Spielart (gleiche Rechnung, anderer Name)" | `gameTypes[].extends` | `saechsischeSpitze` erbt `grand` |
| "Zusätzliche Angabe pro Spiel" | `fields` | `{ "id":"kontra", "type":"bool", "abbr":"K", "label":{…} }` |
| "Angabe nur bei Spielart X / nur wenn Y gesetzt" | `fields[].appliesTo` / `enabledWhen` | `"enabledWhen": "kontra"` (Re nur nach Kontra) |
| "Die nächsten n Spiele zählen doppelt (Bock)" | `state` `windows` + Trigger | `bock.add(playerCount, 2)`; Modifikator `"when":"bock.active","factor":"bock.factor"` |
| "Das nächste Spiel muss ein Ramsch sein" | `state` `queue` + `obligations` + Trigger | `pflicht.push('Grund')`; `allowed` nennt erlaubte Spiele |
| "Beim Erreichen eines Stands …" | `triggers` `afterTotals`, `foreach` | `"when":"total[p] != totalBefore[p] && digitsEqual(total[p], 2)"` |
| "Wenn der Solist verliert / das Spiel X war, dann …" | `triggers` `afterScore` | `"when":"(kontra && lost) || (re && !lost)"` |
| "Letztes Spiel der Spielliste ist …" | Trigger mit `gameNo`/`sheetGames` | `"when":"gameNo == sheetGames - 1"` (Pflicht kommt vor dem letzten Spiel an) |
| "Es wird weitergespielt, solange …" | `sheet.continueWhile`, `maxGames` | `"continueWhile": "pflicht.length > 0"` |
| "Alle Stände ändern sich, wenn …" | Trigger mit `adjust` | `adjust(p, -2 * total[p], 'Heil Satanas')` |
| "Eingabe ist unzulässig, wenn …" | `validations` | `"check":"gameType.id != 'ramsch' \|\| count(verlierer) >= 1"` |
| "Nur bestimmte Spiele sind jetzt erlaubt" | `obligations[].allowed` oder `gameTypes[].availableWhen` | `allowed: "gameType.id == 'ramsch' \|\| …"` |
| "Zähler, der über Spiele läuft" | `state` `counter` | `x.add(1)`, `x.set(0)`, Lesen `x.value` |
| "Kürzel/Hinweis in der Spielliste" | `abbr`, `outcome`, `display.badges`, `legend` | `"text": { "de": "Bock ×{bock.factor}" }` |

**Reihenfolge beachten.** Modifikatoren multiplizieren in Deklarationsreihenfolge; Trigger werden in Deklarationsreihenfolge je Phase ausgewertet und sehen den Zustand des vorigen. Trigger **lesen einen Schnappschuss**:
Zwei Aktionen im selben Trigger beeinflussen ihre Argumente nicht gegenseitig.

**`afterScore` oder `afterTotals`?** `afterScore` für Regeln, die das Spiel selbst auslöst (Kontra gewonnen); `afterTotals` für Regeln, die auf **Stände nach allen Zuschlägen** reagieren (Schnapszahl nach Heil Satanas).

## 3. Beispiel: der Regeltext von "Unser Tisch" und seine Bausteine

Dieser Text gehört zu `examples/unser-tisch.json`. Rechts steht, wo die Regel in der Datei liegt.

| Nr. | Regel in Worten | Baustein in `unser-tisch.json` |
|---|---|---|
| 1 | Es gilt die Skatordnung (Spielwerte, Seeger / Seeger-Fabian). Auf dem Blatt stehen nur die Spielwerte; +50/−50 und 40/30 rechnet der Schreiber erst am Ende ab. | `gameTypes` `trump`/`farbspiel`/`grand`/`null`, globales `scoring` (Blatt) und `scoring`-Einträge mit `into: settlement` |
| 2 | **Kontra** verdoppelt den Spielwert, **Re** (nur nach Kontra) nochmals. Das gilt auch für Null. | Felder `kontra`, `re` (`enabledWhen`), Modifikatoren `kontra`, `re` (Gruppe `standard`) |
| 3 | Ein **gewonnenes Kontra** (der Solist verliert) oder ein **gewonnenes Re** (der Solist gewinnt) startet einen **Bock**: die nächsten *Spielerzahl* Spiele zählen doppelt, ab dem nächsten Spiel. | Zustand `bock` (`windows`), Trigger `kontraBock`, Modifikator `bock` |
| 4 | Ein weiterer Bock reiht sich **hinter** vorhandene ein; Böcke werden nicht übereinandergelegt. | `windows`-Regel (Spec 8), keine eigene Zeile nötig |
| 5 | **Ramsch:** Der Spielwert ist die Augenzahl des Verlierers. Der Verlierer verliert das Doppelte, alle anderen 0. Ein Bock verdoppelt auch den Ramsch. | `gameTypes` `ramsch` (Gruppe `ramsch`, eigene `scoring`); Modifikator `bock` ohne `appliesTo` |
| 6 | **Jungfrau:** Genau ein Spieler ohne Stich verdoppelt den Ramschwert. Zwei wären ein Durchmarsch. | Feld `jungfrau`, `value` von `ramsch` |
| 7 | **Durchmarsch:** Nimmt ein Spieler alle Stiche, bekommt er +120 und es gibt einen Bock. | Feld `durchmarsch`, `value`/`scoring` von `ramsch`, Trigger `durchmarschBock` |
| 8 | **Sächsische Spitze** zählt wie Grand (gleicher Spielwert). | `gameTypes` `saechsischeSpitze` (`extends: grand`) |
| 9 | **Geteilter Arsch:** Hat der Solist genau 60 Augen, zählt das Spiel als verloren, und als Nächstes ist ein Ramsch Pflicht. Bei Gleichstand der Verlierer beim Ramsch verliert jeder den vollen Wert, und als Nächstes ist ein Ramsch Pflicht. | `result`-Option `geteilt`, Trigger `geteilterArschSolo`, `geteilterArschRamsch`, `scoring` `verlierer` |
| 10 | Das **letzte Spiel** der Spielliste ist ein Ramsch. | Trigger `letztesSpiel` (nach Spiel `sheetGames − 1`) |
| 11 | Erreicht ein Spieler eine **Schnapszahl** (alle Ziffern gleich, mindestens zwei, negative zählen, nur beim Erreichen; gemeint ist der Stand auf dem Blatt, ohne Abrechnung), wird ein Ramsch gespielt – je Spieler einer. | Trigger `schnapszahl` (`afterTotals`, `foreach`) |
| 12 | Während ein **Pflichtramsch** offen ist, darf nur Ramsch gespielt werden – oder Grand Hand statt des Ramsch. | `obligations` `pflichtramsch` |
| 13 | Ist ein Pflichtramsch offen, **endet die Spielliste nicht**; er und seine Folgen werden gespielt. | `sheet.continueWhile`, `maxGames` |

"Wenn niemand reizt, wird ein Ramsch gespielt" ist die Spielart-Wahl (Ramsch wird als Spiel eingetragen); eine eigene Regel ist dafür nicht nötig.

## 4. Definition → Regeltext

So formuliert man aus einer Datei die Regeln. Reihenfolge einhalten, nichts erfinden; jede Aussage muss sich auf eine Stelle der Datei beziehen.

1. **Kopf:** `name`, `description`. Spielerzahl aus `table.players`, Geber/Aussitzen aus `table.dealer`, Länge der Spielliste aus `sheet.games`, Verlängerung aus `continueWhile`.
2. **Spielarten:** für jede nicht abstrakte Spielart in Dateireihenfolge: `name`, `group`, `description`, Grundwert (`base`), Formel (`value`, `derived` – in Worten, mit den Zahlen), wann sie als verloren gilt (`lost`), wie sie gewertet wird
   (`scoring` der Spielart, sonst global). Geerbtes mitlesen (`extends`).
3. **Eingaben:** `fields` in Reihenfolge: `label`, Typ/Grenzen/Optionen, wann sie gelten (`appliesTo`) und wann sie aktiv sind (`enabledWhen`).
4. **Modifikatoren:** je `name`, wann sie gelten, welcher Faktor.
5. **Zustand und Auslöser:** je `state` was er merkt; je `trigger`: *wann* (Phase, `foreach`, `when`) *was* (`do`).
6. **Pflichten und Prüfungen:** `obligations`, `validations`: wann die Eingabe eingeschränkt oder abgelehnt wird, mit `message`.
7. **Anzeige:** `abbr`, `outcome`, `badges`, `legend`.
8. **Gegenprobe:** Die `description` der Bausteine mit dem eigenen Text vergleichen. **Widerspricht ein `description` der Formel, gilt die Formel** (nur sie wird ausgewertet); den Widerspruch melden.

**Formeln in Worten – Übersetzungshilfe**

| Formel | Wort |
|---|---|
| `a ? b : c` | "wenn a, dann b, sonst c" |
| `except(all, soloist)` | "alle außer dem Solisten" |
| `count(verlierer) > 1` | "mehr als ein Verlierer" |
| `total[p] != totalBefore[p]` | "der Stand von p hat sich mit diesem Spiel geändert" |
| `digitsEqual(n, 2)` | "n besteht aus mindestens zwei gleichen Ziffern (Vorzeichen zählt nicht)" |
| `any(q, e)` / `every(q, e)` | "für mindestens einen / jeden Spieler q gilt e" |
| `bock.add(n, f)` | "die nächsten n Spiele, hinter vorhandenen Blöcken, zählen f-fach" |
| `pflicht.push('Text', p)` | "ein Pflichtspiel mit Grund 'Text' (für Spieler p) wird vorgemerkt" |
| `adjust(p, d, 'Text')` | "Spieler p bekommt zusätzlich d Punkte (Anmerkung 'Text')" |

## 5. Typische Fehler

- **Namen nicht deklariert.** Jedes Feld/Zustand muss in der Datei stehen; ein Ausdruck sieht nur, was Spec 3.1 erlaubt.
- **`enabledWhen` auf spätere Felder.** Es dürfen nur *vorher* deklarierte Felder gelesen werden.
- **Typen vermischt.** `int(b)` für `bool` → Zahl; Text und Zahl nicht mit `+` mischen; Vergleiche nur zwischen gleichen Typen.
- **Division/Überlauf.** `ceilDiv` nur mit positivem Teiler; 32-Bit-Grenzen.
- **Trigger liest etwas, das er selbst ändert.** Er sieht nur seinen Schnappschuss; die Wirkung zeigt der **nächste** Trigger.
- **Bock beginnt später als gedacht.** `x.add` beginnt mit dem **nächsten** Spiel (`gameNo + 1`) oder hinter vorhandenen Blöcken.
- **`when` in `scoring` verwechselt:** `when` gilt einmal je Eintrag, `delta` je betroffenem Spieler (`target`).
- **Unbekannte Schlüssel.** Jeder nicht in der Spec stehende Schlüssel ist ein Fehler, auch Schreibfehler. Nur `description` ist an den Bausteinen überall erlaubt.
- **Skatordnung beschädigt.** Eine Hausregel ändert die Skatordnung nur bewusst; nach jeder Änderung die Vektoren der Skatordnung prüfen.

## 6. Was sich nicht ausdrücken lässt

Das Kartenspiel selbst (Stiche, Spitzen zählen), Zufall, Zeit, mehrstufige Rückfragen, neue *Arten* von Aktionen oder Zuständen (z. B. eine Bestenliste), Regeln, die das Eintragen **früherer** Spiele rückwirkend ändern.
Solche Wünsche brauchen ein App-Update; die Definition kann sie nicht umgehen.

## 7. Vorlage für eine KI-Anfrage

> Aufgabe: Übersetze die folgenden Tischregeln in eine Tischdefinition (Schema 2).
> Lies zuerst `spec.md`, `schema.json`, `schreiben.md`, `skatregeln.md` und die Beispiele `examples/skatordnung.json` und `examples/unser-tisch.json`.
> Gib genau **eine** vollständige JSON-Datei aus (kopiere die Skatordnung hinein, `extends` nur innerhalb der Datei). Jedes Element mit Wirkung bekommt `description` (de/en).
> Liste danach alle Annahmen, die du treffen musstest, und je Regel einen Testvektor (Spiele, erwartete Werte und Deltas, von Hand gerechnet).
> Fehlt dir ein Baustein, sage es, statt eine Regel anders zu bauen.
>
> Tischregeln: …

Rückrichtung: "Lies `spec.md` und die Datei `…json`. Formuliere die Regeln dieses Tischs in natürlicher Sprache nach `schreiben.md` Abschnitt 4. Melde Widersprüche zwischen `description` und Formeln."
