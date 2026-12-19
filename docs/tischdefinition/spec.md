# Tischdefinition – Spezifikation (Entwurf, Schema 2)

Status: **Entwurf, vollständig beschrieben, noch ohne Code.** Dieses Dokument ist die Referenz; die übrigen Dateien dieses Verzeichnisses
ergänzen sie (siehe [README](README.md)). Normativ sind Spezifikation, JSON Schema ([`schema.json`](schema.json)) und die
Testvektoren zusammen. Widersprechen sie sich, ist das ein Fehler in der Spezifikation.

**Jede Definitionsdatei ist vollständig und eigenständig** (Abschnitt 12). Beispiele liegen in [`examples/`](examples):

| Datei | Zweck |
|---|---|
| `examples/skatordnung.json` | Die offizielle Skatordnung (Seeger / Seeger-Fabian) **als Definition**. Wird als Datei mit der App ausgeliefert und ist die Standarddefinition. |
| `examples/unser-tisch.json` | Skatordnung + Hausregeln: Kontra/Re (auch bei Null), Bock, Ramsch mit Jungfrau/Durchmarsch/Pflichtramsch/geteiltem Arsch, Sächsische Spitze, Ramsch am Ende weiterspielen. |
| `examples/heil-satanas.json` | Skatordnung + kleine Hausregel (Vorzeichen aller Stände invertieren). |
| `examples/*.vectors.json` | Von Hand nachgerechnete **Testvektoren** (Spiele rein, Spielwerte und Wertung raus). Jeder konforme Parser muss sie bestehen. |

## 1. Prinzip

Die App kennt **keine** Sonderregel beim Namen. Sie kennt nur

- das Spielgerüst (Spieler, Spiele einer Spielliste, Geber, laufende Stände),
- eine kleine **Ausdruckssprache** (Abschnitt 3) und
- ein kleines **Vokabular** an Bausteinen: Felder, Spielarten, Modifikatoren, Wertung, Zustand, Trigger, Pflichten.

Alles andere – Namen, Beschriftungen, Eingabefelder, Wertformeln, Auslöser, Texte – steht in der Definition.
Ob "Ramsch" existiert und was er bewirkt, entscheidet allein die Datei. Eine Regel, die sich nicht aus dem Vokabular
zusammensetzen lässt (neuer *Typ* von Baustein), braucht ein App-Update.

Eine Definition ist **Daten, kein Programm**: keine Schleifen, keine Rekursion, kein Zugriff aufs System. Jede
Auswertung ist beschränkt (Abschnitt 11).

## 2. Dateiaufbau

JSON (RFC 8259), UTF-8 ohne BOM. Wurzelschlüssel (alle anderen sind ein Fehler):

| Schlüssel | Pflicht | Bedeutung |
|---|---|---|
| `schema` | ja | Formatversion, hier `2`. |
| `id` | ja | Kennung, `[a-z0-9-]+`. |
| `version` | ja | Semver `x.y.z` der Definition. |
| `name` | ja | Lokalisierter Text. |
| `description` | nein | Lokalisierter Text: Kurzbeschreibung des ganzen Tischs. |
| `table`, `sheet` | ja | Spielgerüst (Abschnitt 4). |
| `fields` | ja | Eingaben (Abschnitt 5). |
| `gameTypes` | ja | Spielarten (Abschnitt 6); mindestens eine nicht abstrakte. |
| `derived` | nein | Globale Zwischenwerte (Abschnitt 6, vor denen der Spielart). |
| `modifiers`, `scoring` | nein / siehe 7 | Modifikatoren und globale Wertung (Abschnitt 7). |
| `state`, `triggers` | nein | Zustand und Auslöser (Abschnitt 8, 9). |
| `obligations`, `validations`, `display`, `legend` | nein | Pflichten, Prüfungen, Anzeige (Abschnitt 10). |
| `signature` | nein | Reserviert für die spätere Signatur. |

**Lokalisierter Text** ist ein Objekt `{ "de": "…", "en": "…" }` (Schlüssel sind Sprachkürzel, mindestens ein Eintrag). Fehlt die gewünschte Sprache,
gilt `en`, dann `de`, dann der erste Eintrag in Dateireihenfolge. Sichtbare Texte stehen nie als nackte Strings.

**`description` an jedem Baustein.** Jedes Objekt, das eine `id` trägt (Feld, Spielart, Modifikator, Wertungseintrag, Zustand, Trigger, Pflicht, Prüfung),
darf ein `description` (lokalisierter Text) tragen. Es **beschreibt die Regel in Worten**, wird nie ausgewertet und verändert kein Ergebnis. Es steht im PDF und
erlaubt Menschen und KI, eine Definition zu lesen und zu überprüfen (siehe [`schreiben.md`](schreiben.md)). Gewünscht ist, dass jede Regel mit Wirkung eines trägt.

**Keine Verweise, kein Mischen.** Eine Definition verweist auf keine andere Datei. Es gibt kein `extends` zwischen Dateien.
Wer Hausregeln zur Skatordnung hinzufügt, liefert die gesamte Definition einschließlich der Skatordnung (Abschnitt 12).
Innerhalb einer Datei kann eine Spielart mit `extends` von einer anderen **derselben Datei** erben (Abschnitt 6).

**Signatur.** Wird später spezifiziert. Das Feld `signature` ist ausdrücklich nicht Teil des signierten Inhalts. Signiert und
gehasht wird die kanonische Form (RFC 8785) der Definition ohne `signature`. Die App prüft die Signatur *vor* dem Parsen.
Weil alle Zahlen Ganzzahlen sind, ist die kanonische Form eindeutig (Schlüssel sortiert, keine Leerzeichen, Zahlen ohne Vorzeichen-Plus/Nullen).

## 3. Ausdruckssprache

Ein Ausdruck ist ein String. Er wird beim Laden in einen Baum übersetzt und auf Typen geprüft – nie als Text ausgeführt. Leerraum zwischen
Tokens ist beliebig.

```
expr    := or ( '?' expr ':' expr )?
or      := and ( '||' and )*
and     := cmp ( '&&' cmp )*
cmp     := add ( ('=='|'!='|'<'|'<='|'>'|'>=') add | 'in' list )?     (nicht verkettbar)
add     := mul ( ('+'|'-') mul )*          (+ auch für Text)
mul     := unary ( ('*'|'/'|'%') unary )*
unary   := ('-'|'!') unary | postfix
postfix := primary ( '.' name | '[' expr ']' | '(' args ')' )*
primary := Zahl | 'Text' | true | false | name | '(' expr ')'
list    := '[' Konstante (',' Konstante)* ']'
args    := ( expr (',' expr)* )?
```

**Lexik.** `Zahl`: Dezimalziffern, ohne Vorzeichen (das Minus ist der unäre Operator), ohne führende Null außer `0`, höchstens 10 Stellen (Wert ≤ 2147483648; nur
direkt unter `-` darf 2147483648 stehen). `Text`: in einfachen Anführungszeichen, `\'` und `\\` als Escape, UTF-8, keine Zeilenumbrüche. `name`: `[A-Za-z_][A-Za-z0-9_]*`,
Groß-/Kleinschreibung zählt. Reserviert: `true`, `false`, `in`. `Konstante` ist eine Zahl (mit optionalem `-`) oder ein Text; alle Konstanten einer Liste haben denselben Typ.

**Typen.** `int` (32 Bit, mit Überlaufprüfung), `bool`, `text`, `player` (Index, `-1` = nicht gesetzt), `playerSet`. Es gibt keine impliziten Umwandlungen:
`int(b)` macht aus `bool` 0/1. `&&`, `||`, `!` nur für `bool`; `?:` verlangt eine `bool`-Bedingung und gleiche Typen in beiden Zweigen; `+` auf `int` oder auf `text`;
`<`, `<=`, `>`, `>=` nur auf `int`; `==`/`!=` zwischen gleichen Typen (`int`, `bool`, `text`, `player`; `playerSet` nur über Funktionen). Der Typ eines Ausdrucks steht beim Laden fest.
`x in [a, b]` ist `x == a || x == b` für `int`/`text`.

**Namen und Sichtbarkeit.** Welche Namen in welchem Ausdruck sichtbar sind, zeigt die Tabelle in Abschnitt 3.1. Ein nicht sichtbarer Name ist ein Ladefehler.

| Name | Typ | Bedeutung |
|---|---|---|
| `playerCount` | int | Spielerzahl des Tischs. |
| `index` | int | 0-basierter Index des Spiels (`gameNo - 1`). Nur in `table`. |
| `gameNo` | int | 1-basierte Nummer des Spiels, das gerade eingetragen/ausgewertet wird. |
| `sheetGames` | int | Länge der Spielliste (`sheet.games`). |
| `dealer` | player | Geber dieses Spiels. |
| `all`, `active` | playerSet | alle Spieler; Spieler, die mitspielen (ohne aussitzenden Geber). |
| *Feld-Id* | je Feldtyp | Wert der Eingabe (Abschnitt 5). Nicht anwendbare oder deaktivierte Felder liefern ihren Standardwert. |
| `gameType.id`, `gameType.group` | text | gewählte Spielart, Gruppe. |
| `base`, *derived-Id* | je Ausdruck | Rechengrößen. |
| `value` | int | endgültiger Spielwert (nach Modifikatoren). |
| `lost` | bool | Ergebnis der Spielart-Formel `lost`. |
| `target` | player | in `scoring[].delta`: der gerade betroffene Spieler. |
| `total[p]`, `totalBefore[p]` | int | Blattstand (ohne Abrechnungspunkte) von Spieler `p` jetzt / vor diesem Spiel (`p` ist ein `player`-Ausdruck; ungesetzt oder außerhalb → Fehler). |
| *Zustand*`.…` | – | je Zustandstyp (Abschnitt 8). |
| *Laufvariable* | player | in `foreach` und in den Quantoren. |

Enum-Felder liefern die Options-Id als `text` (`result == 'won'`). `suit.base` liest die Eigenschaft `base` (`props`) der gewählten Option; die Eigenschaft muss bei **allen**
Optionen vorhanden sein und überall denselben Typ (`int`, `text` oder `bool`) haben.

**Funktionen.**

| Funktion | Ergebnis |
|---|---|
| `int(b)` | `bool` → 0/1. |
| `abs(x)`, `min(a,b)`, `max(a,b)` | `int`. `abs(-2147483648)` ist ein Überlauf. |
| `ceilDiv(a,b)` | kleinste ganze Zahl ≥ a/b; nur für b > 0. |
| `digitsEqual(n, k)` | `bool`: alle Dezimalziffern von \|n\| sind gleich und es sind mindestens `k` (≥ 1, Konstante). |
| `isSet(p)` | `bool`: Spieler gesetzt. |
| `set(p)` | `playerSet` mit `p`; leer, wenn `p` nicht gesetzt ist. |
| `except(s, p)` | `s` ohne `p`; ist `p` nicht gesetzt, ist das Ergebnis `s`. |
| `count(s)`, `has(s, p)` | Anzahl; Enthaltensein. |
| `isA('typ')` | `bool`: die Spielart ist `typ` oder erbt (auch mehrstufig) von ihm. `'typ'` ist ein Textliteral und muss eine Spielart der Datei sein. |
| `label(p)` | `text`: Anzeigename des Spielers, leer wenn nicht gesetzt. |
| `any(q, e)`, `every(q, e)`, `countIf(q, e)` | Quantoren über alle Spieler `0 … playerCount-1`; `q` ist ein neuer Name (`player`), `e` ein `bool`. `any` über null Spieler ist falsch, `every` wahr. Verschachtelung ist erlaubt, `q` darf keinen sichtbaren Namen verdecken. |

Es gibt keine weiteren Funktionen. Die Auswertung ist frei von Nebenwirkungen.

### 3.1 Sichtbarkeit je Ausdrucksort

| Ort | sichtbar |
|---|---|
| `table.players`, `sheet.games` | `playerCount` |
| `table.dealer.index`, `.sitsOut` | `playerCount`, `index` (`sheetGames` ist hier noch nicht sichtbar) |
| `sheet.continueWhile`, `sheet.maxGames` | `playerCount`, `sheetGames`, `gameNo`, `all`, `active`, `dealer`, `total[p]`, Zustand (nach dem letzten Spiel) |
| Feld `appliesTo` | `playerCount`, `gameType.*`, `isA(..)` |
| Feld `enabledWhen` | `playerCount`, `gameType.*`, Zustand, **vorher deklarierte** Felder |
| Spielart `availableWhen` | `playerCount`, `gameNo`, `sheetGames`, `dealer`, `all`, `active`, `total[p]`, Zustand (Zustand **vor** dem Spiel) |
| `obligations[].allowed`, `validations[].check` | `playerCount`, `gameNo`, `sheetGames`, `dealer`, `all`, `active`, `total[p]`, Zustand (vor dem Spiel), `gameType.*`, `isA`, alle Felder |
| globales und Spielart-`derived`, `base` | wie oben und die Rechengrößen **davor** (`base` erst nach seiner Auswertung) |
| `value`, `lost`, `outcome` der Spielart | zusätzlich alle `derived` und `base`; `lost` und `outcome` auch `value`; `outcome` auch `lost` |
| `modifiers[].appliesTo` | `playerCount`, `gameType.*`, `isA` |
| `modifiers[].when`, `.factor` | wie `derived`, aber ohne `value`, `lost` |
| `scoring[].who`, `.when`, `.delta` | alles aus dem Spiel inkl. `value`, `lost`; in `delta` zusätzlich `target` |
| `triggers[].when`, `do`-Argumente | alles aus dem Spiel inkl. `value`, `lost`, `total[p]`, `totalBefore[p]`; Zustand wie im Schnappschuss (Abschnitt 9) |
| `obligations[].message`, `display.badges[].text`/`when` | siehe Abschnitt 10 |

## 4. Spielgerüst

```json
"table": { "players": { "min": 3, "max": 5 },
           "dealer":  { "index": "index % playerCount", "sitsOut": "playerCount >= 4" } },
"sheet": { "games": "12 * playerCount", "continueWhile": "false", "maxGames": "12 * playerCount + 24" }
```

- `players.min`/`max`: Ganzzahlen, 2 ≤ min ≤ max ≤ 8 (Konstanten, keine Ausdrücke).
- `dealer.index` (`int`, 0 … playerCount-1) bestimmt `dealer` für das Spiel mit dem gegebenen `index`; `sitsOut` (`bool`) legt fest, ob der Geber nicht mitspielt (`active` = `all` ohne Geber).
- `sheet.games` ist die Länge der Spielliste (`sheetGames`; eine Konstante je Tisch). `continueWhile` (Standard `false`): ist `gameNo >= sheetGames` und der Ausdruck wahr, geht es weiter.
  `maxGames` (Standard `sheetGames + 60`) ist die harte Obergrenze; sie darf 240 nicht überschreiten.

## 5. Felder (`fields`)

Eingaben pro Spiel. Die App baut daraus das Eingabeblatt in Deklarationsreihenfolge.

| Schlüssel | Pflicht | Bedeutung |
|---|---|---|
| `id` | ja | `[a-z][A-Za-z0-9]*`, eindeutig unter Feldern, Rechengrößen und Zuständen; nicht `gameType`, `total` … (Abschnitt 3). |
| `type` | ja | `bool`, `int`, `enum`, `player`, `playerSet`. |
| `min`, `max` | bei `int` | Grenzen (Konstanten, min ≤ max, im 32-Bit-Bereich). |
| `options` | bei `enum` | Liste `{ id, label, description?, props? }`; mindestens eine; `id` eindeutig. `props` ist ein Objekt aus Namen und Konstanten (`int`/`text`/`bool`). |
| `from` | bei `player` | `active` oder `all`: wählbare Spieler. Bei `playerSet` optional, Standard `all`. |
| `optional` | nein | bei `player`: darf ungesetzt bleiben. |
| `default` | nein | Standardwert: `bool` false, `int` min (muss in [min,max] liegen), `enum` erste Option (oder Options-Id), `player` ungesetzt, `playerSet` leer. `player` darf keinen `default` tragen. |
| `label` | ja | lokalisierter Text. |
| `help`, `description` | nein | lokalisierte Texte (`help` = Eingabehilfe in der App, `description` = Regel). |
| `abbr` | nein | Kürzel (1 bis 4 Zeichen). Bei `bool`: erscheint in der Spielliste, wenn der Wert wahr ist. Bei den anderen Typen: Präfix des Werts in der Spalte "Angaben" (nur mit `showInSheet`). |
| `showInSheet` | nein | `true`: der wirksame Wert des Felds steht in der Spielliste in der Spalte "Angaben" (Standard `false`). Darstellung: `enum` = Label der Option; `int` = `abbr` + Zahl; `player` = `abbr` + Spielernummer (Anzeige, 1-basiert), wenn gesetzt; `playerSet` = `abbr` + Nummern, durch Komma getrennt, wenn nicht leer; `bool` = nicht zulässig (nutze `abbr`). Nur wenn das Feld für die Spielart gilt. |
| `appliesTo` | nein | `bool`-Ausdruck über Spielart: wann das Feld gilt (Standard: immer). |
| `enabledWhen` | nein | `bool`-Ausdruck über vorher deklarierte Felder und Zustand: sonst gilt der Standardwert (Standard: immer aktiv). |

**Wirksamer Wert.** Ein Feld ist *anwendbar*, wenn `appliesTo` wahr ist, und *aktiv*, wenn es anwendbar ist und `enabledWhen` wahr ist. Der wirksame Wert ist der Eingabewert, wenn das Feld
aktiv ist, sonst der Standardwert; ein anwendbares, aber nicht aktives Feld ignoriert eine übermittelte Eingabe. Ein `player`-Feld ohne `optional`, das aktiv ist, **muss** einen Wert haben (sonst ist
die Eingabe ungültig). Ein nicht anwendbares Feld darf im Spielprotokoll **nicht** vorkommen (Fehler). Die App liest Felder in Deklarationsreihenfolge; `enabledWhen` sieht den wirksamen Wert vorheriger Felder.

`bool`-Felder mit `abbr` erscheinen als Kürzel in der Spielliste, wenn ihr wirksamer Wert wahr ist; Felder mit `showInSheet` in der Spalte "Angaben".

## 6. Spielarten (`gameTypes`)

| Schlüssel | Pflicht | Bedeutung |
|---|---|---|
| `id` | ja | `[a-z][A-Za-z0-9]*`, eindeutig. |
| `name` | bei nicht abstrakt | Anzeigename (lokalisiert). |
| `description` | nein | Regel in Worten. |
| `group` | ja (nach Vererbung) | Gruppe, frei wählbar; die App zeigt die Spielarten gruppiert, in Dateireihenfolge. Die Gruppe hat keine eingebaute Bedeutung. |
| `abstract` | nein | true: nur zum Erben, nicht wählbar, braucht kein `name`/`value`. |
| `extends` | nein | Id einer anderen Spielart derselben Datei (keine Zyklen). |
| `base` | nein | `int`-Ausdruck für den Grundwert (Variable `base`). |
| `derived` | nein | Liste `{id, expr}` von Zwischenwerten, der Reihe nach ausgewertet (`id` eindeutig, nicht doppelt zu Feldern). |
| `value` | ja (nach Vererbung, nicht abstrakt) | `int`-Ausdruck für den Spielwert vor den Modifikatoren. |
| `lost` | nein | `bool`-Ausdruck. Standard `false`. |
| `outcome` | nein | `text`-Ausdruck für die Ergebnisspalte der Spielliste. Standard leer. |
| `scoring` | nein | eigene Wertung (Abschnitt 7), **ersetzt** die globale vollständig. |
| `availableWhen` | nein | `bool`: ob die Spielart gerade wählbar ist (Standard: ja). |

**Vererbung.** Eine Spielart mit `extends` übernimmt jeden Schlüssel des Vorgängers (außer `id`, `abstract`, `extends`), den sie selbst nicht setzt; **ein gesetzter Schlüssel ersetzt den geerbten
vollständig**, auch `derived` (die Liste wird nicht gemischt) und `scoring`. Die Auflösung ist mehrstufig. Ein nicht abstrakter Typ muss nach der Auflösung `name`, `group`, `value` haben und
entweder eine eigene Wertung oder die globale. Das Wort `base` in einem Ausdruck ist nur zulässig, wenn die aufgelöste Spielart `base` definiert.

**Globales `derived`** (Wurzelschlüssel, gleiche Form) wird vor dem `derived` der Spielart ausgewertet und steht vor `base`; es darf weder `base` noch `value` lesen.

**Auswertungsreihenfolge innerhalb einer Spielart:** globales `derived` → `base` → `derived` der Spielart → `value` → Modifikatoren → `lost` → `outcome`.

## 7. Modifikatoren (`modifiers`) und Wertung (`scoring`)

**Modifikator:** `{ id, name, description?, abbr?, appliesTo?, when?, factor }`. Er gilt, wenn `appliesTo` (Standard wahr) und `when` (Standard wahr) wahr sind; der Spielwert wird mit
`factor` (`int`, bei Überlauf Fehler) multipliziert. Alle zutreffenden Modifikatoren multiplizieren sich in Deklarationsreihenfolge, jeweils auf das Zwischenergebnis (Ganzzahlmultiplikation, keine Rundung). `abbr` steht als Kürzel in der Spielliste, wenn der
Modifikator gilt. Ein `factor` ≤ 0 ist erlaubt (kein Sonderfall).

**Wertung:** Liste `{ id, description?, who, when?, delta, into? }`. `who` ist ein `playerSet`-Ausdruck, `when` ein `bool` (Standard wahr, einmal je Eintrag ausgewertet), `delta` ein `int`, ausgewertet **je betroffenem Spieler** (`target`).
Das Ergebnis des Spiels ist je Spieler die Summe aller Einträge in Deklarationsreihenfolge. `into` bestimmt, wohin ein Eintrag bucht:

- `"sheet"` (Standard): auf das **Blatt**. Diese Punkte stehen in der Spielliste (`deltas`) und bilden die laufenden Stände `total`.
- `"settlement"`: in die **Abrechnung**. Diese Punkte (`settlement`) werden je Spiel mitgeführt, aber erst **nach dem Ende des Blatts** zu den Ständen addiert. Kein Ausdruck, kein Trigger und keine Pflicht sieht sie:
  `total`, `totalBefore`, `adjust` usw. rechnen immer nur mit dem Blatt. Das entspricht dem Papier: Der Schreiber trägt laufend nur die Spielwerte ein und rechnet Gewinn-/Verlustpunkte erst am Ende des Blatts aus.

Endstand je Spieler = Summe der Blattpunkte (nach allen Zuschlägen aus Triggern) + Summe der Abrechnungspunkte. Das globale `scoring` (Wurzel) gilt für jede Spielart ohne eigenes `scoring`; mindestens eines von beiden muss für jede
nicht abstrakte Spielart existieren.

## 8. Zustand (`state`) und Aktionen

Zustand wird pro Tisch geführt, `{ id, type, description?, … }`. Drei Typen:

| Typ | Deklaration | Lesen | Aktionen |
|---|---|---|---|
| `counter` | `initial` (int, Standard 0) | `.value` (int) | `x.set(n)`, `x.add(n)` |
| `queue` (FIFO) | – | `.length` (int), `.head.text` (text), `.head.player` (player) | `x.push(text)`, `x.push(text, player)`, `x.clear()` |
| `windows` | `policy: "queue"` (Pflicht, einzige) | `.active` (bool), `.factor` (int) | `x.add(länge, faktor)` |

`queue.head` bei leerer Schlange: `text` leer, `player` ungesetzt (kein Fehler). Eine Warteschlange fasst höchstens 50 Einträge; ein Überlauf ist ein Auswertungsfehler.

**windows.** Ein Zustand dieses Typs hält eine Liste von Blöcken `(start, länge, faktor)` über **Spielnummern** (`gameNo`). `x.add(länge, faktor)` (`länge` ≥ 1, `faktor` ≥ 1) legt einen neuen Block an:
`start = max(aktuelles gameNo + 1, Ende des letzten vorhandenen Blocks)`, wobei das Ende `start + länge` (exklusiv) ist. Blöcke überlappen nie. Für das Spiel `g` gilt: `x.active` ist wahr, wenn ein Block
`start ≤ g < start + länge` enthält, und `x.factor` ist dessen Faktor, sonst 1. Bei mehr als 100 Blöcken Fehler. Beispiel: `bock.add(3, 2)` nach Spiel 7 → Spiele 8, 9, 10 mit Faktor 2; weitere `bock.add(3, 2)` nach Spiel 8 → Spiele 11, 12, 13.

**`adjust(spieler, delta, 'Text')`** bucht einen Zuschlag auf das gerade ausgewertete Spiel: `delta` (`int`) wird sofort zum Stand des Spielers addiert **und** zum Ergebnis dieses Spiels
(`deltas` im Spielprotokoll). Der Text erscheint in der Spielliste als Anmerkung zum Spiel; gleiche Texte werden nur einmal geführt (Reihenfolge des ersten Auftretens). Die Summe der Deltas bleibt damit immer die Differenz der Stände.

Aktionen stehen in Triggern als Aufruf-Strings (Syntax wie Ausdrücke, nur ein einzelner Aufruf `zustand.methode(args)` bzw. `adjust(args)`). Die Argumente sind Ausdrücke; `x.push` und `x.add` sind keine Ausdrücke und haben keinen Wert.

## 9. Auswertung je Spiel (normativ)

Die Reihenfolge ist fest. Dabei ist `gameNo` die Nummer des gerade eingetragenen Spiels (1-basiert), der Zustand zu Beginn ist der Zustand nach dem vorigen Spiel.

1. **Eingabe prüfen:** Typen und Grenzen, anwendbare/aktive Felder (Abschnitt 5), `availableWhen` der Spielart, `obligations[].allowed`, `validations[].check` (in dieser Reihenfolge, die erste Verletzung
   gilt). Bei Fehler wird das Spiel nicht eingetragen und die Meldung der Verletzung gezeigt (`message`; bei `availableWhen` und Typfehlern ein Standardtext).
2. **Rechengrößen:** wirksame Felder bestimmen, globales `derived`, `base`, `derived` der Spielart.
3. **Wert:** `value` der Spielart, dann alle zutreffenden **Modifikatoren** → endgültiger `value`. Dann `lost`, dann `outcome`.
4. **Wertung:** Deltas berechnen (Abschnitt 7); Einträge mit `into: sheet` auf die Stände buchen, solche mit `into: settlement` nur in die Abrechnung des Spiels schreiben. `totalBefore[p]` bleibt der Stand vor diesem Spiel, `total[p]` ist der Stand jetzt.
5. **Pflicht verbrauchen:** Für jede Pflicht (`obligations`) mit nicht leerer Warteschlange entfällt ihr Kopf (gilt für **jedes** gespielte Spiel, auch wenn `allowed` ohnehin wahr wäre).
6. **Trigger `afterScore`** in Deklarationsreihenfolge. Jeder Trigger liest den Zustand und die Stände nach dem vorigen Trigger (einschließlich dessen `adjust`).
7. **Trigger `afterTotals`** wie 6; sie sehen die Stände nach allen Zuschlägen aus Schritt 6.
8. **Ende der Spielliste:** Ist `gameNo >= sheetGames`, geht es nur weiter, wenn `sheet.continueWhile` wahr ist und `gameNo < maxGames`. Sonst ist die Spielliste voll.

**Trigger:** `{ id, description?, on, foreach?, when?, do }`. `on` ist `afterScore` oder `afterTotals`. `when` (Standard wahr) ist ein `bool`. `do` ist eine nicht leere Liste von Aktionen. `foreach: "p"` wiederholt `when` und `do` für
`p` = 0 … playerCount-1 aufsteigend (`p` ist ein `player`).

**Schnappschuss.** Ein Trigger wertet **alle** seine Ausdrücke (`when` und die Argumente aller Aktionen, für alle `foreach`-Durchläufe) gegen den Zustand und die Stände **am Beginn dieses Triggers** aus. Erst danach werden die Aktionen
in der Reihenfolge Spieler aufsteigend, dann `do`-Reihenfolge angewendet. Aktionen wirken auf den Zustand, den der nächste Trigger sieht. Treffen mehrere Aktionen dieselbe Warteschlange oder `windows`, werden sie nacheinander angewendet.

**Fehler.** Ein Auswertungsfehler (Überlauf, Division durch 0, Grenzen, Warteschlangenüberlauf) in irgendeinem Schritt verwirft das gesamte Spiel; Zustand und Stände bleiben wie vor dem Spiel.

## 10. Pflichten, Prüfungen, Anzeige

- **`obligations`:** `{ id, description?, queue, allowed, message }`. `queue` nennt einen Zustand vom Typ `queue`. Solange die Warteschlange nicht leer ist, darf nur ein Spiel eingetragen werden, für das
  `allowed` wahr ist (sonst ist die Eingabe ungültig, Meldung `message`). `message` wird als Hinweis über dem Eingabeblatt gezeigt, solange die Warteschlange nicht leer ist.
- **`validations`:** `{ id, description?, check, message }` – `check` muss wahr sein.
- **Texte mit `{…}`.** In `message` und `display.badges[].text` steht `{ausdruck}` für eingesetzte Werte: `int` als Dezimalzahl ohne Füllung, `text` unverändert, `player` als `label()`; andere Typen sind ein Ladefehler.
  `{{` und `}}` sind wörtliche Klammern. Der Ausdruck wird je Sprachvariante des Textes gleich ausgewertet. In `message` sind Zustand, `playerCount`, `gameNo` (Nummer des **nächsten** Spiels), `sheetGames`, `dealer`, `all`, `active` und `total[p]`
  sichtbar, nicht aber Felder; ein Fehler beim Einsetzen ergibt den Text ohne Ersetzung (nur Anzeige, nie Rechnung).
- **`display.badges`:** `{ when, text }` – Marker an der Zeile des Spiels in der Tabelle. `when` und `text` sehen den Zustand **zu Beginn dieses Spiels**, die wirksamen Felder, `value`, `lost`, `gameNo`, `gameType.*`.
- **`legend`:** lokalisierter Text unter der Spielliste.

**Spielliste (PDF), Anzeigeregeln.** Die Darstellung ist nicht normativ, der Inhalt schon: Je Spiel Nummer, Name der Spielart, Angaben (Felder mit `showInSheet`, in Feldreihenfolge, durch Leerzeichen getrennt), Kürzel (`abbr` aller aktiven `bool`-Felder mit wahrem Wert und aller zutreffenden Modifikatoren),
`outcome`, Spielwert, Badges, Anmerkungen aus `adjust`, Blattpunkte (Deltas) je Spieler; unten die Blattsummen je Spieler. Ist die Spielliste voll und gibt es Abrechnungspunkte, folgt darunter die **Abrechnung**: je Spieler die Summe der Abrechnungspunkte und der **Endstand** (Blattsumme + Abrechnung). Dazu `legend`; die Kürzel mit Namen dürfen als Legende ergänzt werden. Spaltenüberschriften je Spieler sind die Spielernamen.

## 11. Validierung und Grenzen

Beim Laden: Schema, Typprüfung aller Ausdrücke (Abschnitt 3), Sichtbarkeit (3.1), bekannte Namen und Funktionen, `extends` auflösbar und zyklenfrei, ids eindeutig in ihrem Namensraum, Referenzen (`isA`, `queue`) vorhanden,
`enabledWhen` nur auf vorherige Felder. **Jeder Verstoß ist ein Fehler** – es gibt keine stillen Ersatzwerte, unbekannte Schlüssel werden abgelehnt (Abschnitt 12).

Grenzen (Hartwerte, Definitionen können sie nicht anheben): Ausdruckstiefe 32 (Verschachtelung), 10 000 Auswertungsschritte (Knotenauswertungen) pro Spiel, Warteschlange 50,
Blöcke je `windows` 100, Dateigröße 256 KiB, höchstens 240 Spiele je Tisch, höchstens 8 Spieler, `foreach` und Quantoren nicht mehr als 2 Ebenen tief. Ein Auswertungsfehler beim Eintragen eines Spiels bricht nur dieses Spiel ab.

## 12. Eigenständigkeit, Eindeutigkeit, Nachrechnen

**Eigenständig.** Die Definition, die ein Tisch benutzt, enthält alle Regeln dieses Tischs – auch die der Skatordnung als Kopie.
Ändert sich die offizielle Skatordnung, erscheint eine neue Version von `skatordnung.json` als Datei. Das ist ein Daten-Update und
kein Umbau des Codes. Bereits gespielte Tische und ihre PDFs behalten die Definition, mit der sie gespielt wurden.
Hilfswerkzeuge dürfen Dateien aus Teilen zusammensetzen (so sind die Beispiele entstanden); die App und andere Parser kennen nur das fertige Ergebnis.

**Eindeutig.** Zwei konforme Implementierungen müssen aus derselben Definition und denselben Eingaben **bit-genau dieselben**
Ergebnisse liefern. Dazu gilt:

- **Datei:** Doppelte Schlüssel, unbekannte Schlüssel und Nicht-Ganzzahlen (Brüche, Exponenten) sind Fehler. Ganzzahlen müssen im 32-Bit-Bereich liegen.
- **Ganzzahlen:** 32 Bit mit Vorzeichen; Überlauf ist ein Fehler. `/` schneidet zur Null hin ab; `%` hat das Vorzeichen des Dividenden;
  Division oder Rest durch 0 ist ein Fehler. `ceilDiv(a, b)` ist die kleinste ganze Zahl ≥ a/b und nur für b > 0 definiert.
- **Auswertung:** strikt von links nach rechts; `&&`, `||` und `?:` werten kurz (der nicht benötigte Teil wird nicht ausgewertet, auch nicht auf Fehler).
- **Vergleiche:** `==` und `!=` nur zwischen gleichen Typen; Text wird Zeichen für Zeichen (Unicode-Codepoints) verglichen.
- **Mengen und Reihenfolgen:** `playerSet` ist aufsteigend und ohne Duplikate. Listen werden in Deklarationsreihenfolge verarbeitet,
  `foreach` aufsteigend nach Spieler, Trigger einer Phase in Deklarationsreihenfolge, Wertungseinträge in Deklarationsreihenfolge (Deltas desselben Spielers werden addiert).
- **Nicht gesetzt:** `except(all, soloist)` mit nicht gesetztem `soloist` ergibt `all`; `set(p)` mit nicht gesetztem `p` ergibt die leere Menge.
- **Standardwerte:** siehe Abschnitt 5 (wirksamer Wert).

**Nachrechnen: das Spielprotokoll.** Jede Ausgabe (XML-Anhang, QR-Code, spätere Formate) beschreibt einen Tisch als Folge von Spielen
mit Spielart und Feldwerten – nie als fertige Wertungsformeln:

```json
{ "schema": 2,
  "definition": "<SHA-256 der kanonischen Definition, 64 Hex-Zeichen>",
  "playerCount": 3,
  "games": [
    { "gameType": "farbspiel",
      "fields": { "soloist": 0, "suit": "kreuz", "faktor": 3, "hand": true },
      "result": { "value": 48, "deltas": [48, 0, 0], "settlement": [50, 0, 0] } } ] }
```

Spieler sind überall **0-basiert** (Anzeige "Spieler 1" = Index 0). In `fields` fehlen Felder mit Standardwert und alle nicht anwendbaren; `playerSet` ist eine aufsteigende Liste,
ein nicht gesetzter `player` fehlt, ein `bool` ist `true`/`false`, ein `enum` die Options-Id, ein `int` eine Ganzzahl. `result` ist der vom Schreiber behauptete Wert (Spielwert und Deltas inklusive `adjust`); ein Prüfer rechnet aus `fields` nach und vergleicht.
Ein Prüfer akzeptiert ein Protokoll nur, wenn jedes Spiel nach Abschnitt 9 gültig ist (Eingabeprüfung, Pflichten!) und, falls vorhanden, `result` übereinstimmt.

**XML-Form (`spielliste.xml`).** Namespace `urn:meekorah:skat:spielprotokoll:2`, abbildungstreu zum JSON:

```xml
<spielprotokoll xmlns="urn:meekorah:skat:spielprotokoll:2" definition="<sha256>" playerCount="3" created="2026-12-19T20:00:00Z">
  <player index="0">Anna</player>            <!-- nur Anzeige, optional, nie Teil der Rechnung -->
  <game gameType="farbspiel">
    <field id="soloist">0</field>
    <field id="suit">kreuz</field>
    <field id="faktor">3</field>
    <field id="hand">true</field>
    <field id="verlierer">0 2</field>         <!-- playerSet: aufsteigende Indizes, Leerzeichen getrennt -->
    <result value="48"><delta player="0">48</delta><delta player="1">0</delta><delta player="2">0</delta><settlement player="0">50</settlement><settlement player="1">0</settlement><settlement player="2">0</settlement></result>
  </game>
</spielprotokoll>
```

**QR-Code (Version 2).** Byte-Modus (ISO-8859-1), Fehlerkorrektur L. Nutzdaten: `0x53 0x02`, die ersten 4 Byte des Definitions-SHA-256, 1 Byte `playerCount`, 1 Byte Anzahl der Spiele, dann ein Bitstrom (höchstwertiges Bit zuerst, am Ende mit
Nullbits auf ganze Bytes aufgefüllt). Je Spiel: Spielart als Index unter den nicht abstrakten Spielarten in Dateireihenfolge (`ceil(log2(n))` Bit, bei n=1 kein Bit); danach je **anwendbarem** Feld in Deklarationsreihenfolge:
`bool` 1 Bit; `int` `ceil(log2(max-min+1))` Bit für `wert-min`; `enum` `ceil(log2(Optionen))` Bit für den Optionsindex; `player` `ceil(log2(playerCount))` Bit (bei `optional` davor ein Anwesenheitsbit); `playerSet` `playerCount` Bit (Bit i = Spieler i, Spieler 0 zuerst).
Geschrieben wird immer der **wirksame** Wert (Standard bei nicht aktiven Feldern). Der QR enthält kein `result`. Er ist nur mit der passenden Definition lesbar.

**Einbettung ins PDF.** Das PDF enthält die **unveränderten Bytes** der benutzten Definitionsdatei als Anhang `tischdefinition.json`
(mit Signatur, falls vorhanden) und das Spielprotokoll als `spielliste.xml`. Kennung der Definition ist der SHA-256 der kanonischen Form ohne `signature`.

**Fortsetzen.** Ein PDF darf auch von einem **unfertigen** Tisch stammen (weniger Spiele als `sheet.games`). Es dient dann als Speicherstand: Eine Implementierung liest `tischdefinition.json` und `spielliste.xml`,
prüft, dass die Kennung im Protokoll zur eingebetteten Definition passt, spielt alle Spiele nach Abschnitt 9 neu ein (abgelehnte Spiele oder abweichende `result`-Werte machen die Datei ungültig) und setzt den Tisch mit dem berechneten Zustand
(Stände, Zustand, offene Pflichten) fort. Nichts davon wird aus dem PDF-Inhalt außer den beiden Anhängen übernommen. Die Definition aus einem PDF unterliegt denselben Prüfungen (und später derselben Signaturprüfung) wie jede geladene Definition.

**Konformität.** `examples/*.vectors.json` enthalten Spiele mit erwarteten Ergebnissen. Ein Parser ist konform, wenn er alle Vektoren seiner
Definition besteht und jeden Fehlerfall aus Abschnitt 11 ablehnt. Weitere Vektoren (Fehlerfälle, Grenzen) kommen mit der Implementierung dazu.
Ein Vektor hat `name`, `playerCount`, `games` (`gameType`, `fields`) und `expect` (je Spiel `value`, `deltas` und – falls die Definition `settlement`-Einträge hat – `settlement`; beides je Spieler); optional `reject` (Index eines Spiels, das abgelehnt werden muss, statt `expect`).

## 13. Offene Punkte

1. **Heil Satanas und Schnapszahl.** Die Inversion läuft in `afterScore`, `afterTotals` sieht danach den neuen Stand; ein Stand von `-666` ist damit
   eine Schnapszahl. (Nur relevant, wenn eine Definition beides enthält.)
2. **Update der Skatordnung.** Vorerst als Asset mit der App. Ein Nachladen einer neuen, mit demselben Schlüssel signierten Skatordnung ohne App-Update ist möglich, sobald die Signatur steht.
3. **Signatur.** Algorithmus, Schlüsselverteilung und Aufbau von `signature` folgen später.
4. **Spielliste (PDF).** Das bisherige feste Layout muss auf Abschnitt 10 umgestellt werden.
5. **Basis als Asset und als Testreferenz.** Die App lädt `skatordnung.json`. Die handgeschriebene Rechnung bleibt nur im Testcode als Gegenprobe; ein Test belegt, dass beide dasselbe ergeben.
