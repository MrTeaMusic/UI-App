# Swing-Klausurtrainer

Eine Desktop-App zum Lernen für die Klausur **User Interaction** (Java Swing/AWT, 14.12.2026).
Du liest Erklärungen, schreibst echten Java-Code, und die App kompiliert ihn mit dem **echten Java-Compiler**,
startet dein Programm (Swing-Fenster öffnen sich wirklich) und prüft, ob alle geforderten Bausteine da sind.

## Starten in IntelliJ

1. **File → Open…** und diesen Ordner wählen. IntelliJ erkennt das Maven-Projekt (`pom.xml`) automatisch.
2. Unter **File → Project Structure → Project → SDK** ein **JDK 17 oder neuer** einstellen.
   Wichtig: ein JDK, keine reine JRE, denn der Trainer braucht den eingebauten Compiler.
3. Oben rechts die Run-Konfiguration **Klausurtrainer** wählen und auf den grünen Pfeil klicken.
   (Alternativ: `src/main/java/trainer/App.java` öffnen → Rechtsklick → *Run 'App.main()'*.)

Ohne IntelliJ: `mvn package` und dann `java -jar target/swing-klausurtrainer-1.0.jar` (das JAR enthält alles).

## Was drin ist

| Bereich | Inhalt |
|---|---|
| **Lernpfad** | 9 Kapitel von Java-Grundlagen bis Theorie, jeweils mit Erklärung und Beispielen |
| **Code-Aufgaben** | 38 Aufgaben, in denen du Code schreibst. Manche haben gegebene Klassen (z. B. das Model) als Tab dabei |
| **Altklausuren** | 2022 (Arbeitszeit), 2023 (Tortendiagramm), 2024 (Längen-Umrechner) mit allen Dateien, 100-Minuten-Uhr und Bewertung je Teilaufgabe |
| **Spielwiese** | Freies Üben mit beliebig vielen Dateien (View, Controller, Model, Launcher …) |

## So arbeitest du mit einer Aufgabe

| Knopf | Kürzel | Was passiert |
|---|---|---|
| **Kompilieren** | Strg+B | Der echte Compiler übersetzt deinen Code. Fehler werden rot markiert, mit Erklärung auf Deutsch. Klick auf einen Fehler springt hin. |
| **▶ Ausführen** | F5 | Kompiliert und startet dein Programm in einer eigenen JVM. Ausgaben stehen in der Konsole. Hat eine Klasse kein `main`, aber erweitert `JFrame` oder `JPanel`, zeigt der Trainer eine Vorschau. |
| **✓ Prüfen** | Strg+Enter | Kompiliert und hakt die Anforderungen links ab. Kompiliert alles und sind alle Bausteine da, ist die Aufgabe erledigt. |
| **Lösung** | | Zeigt die Musterlösung (erst selbst versuchen!). |
| **Zurücksetzen** | | Zurück zum Ausgangscode. |

Auf dem Mac gilt ⌘ statt Strg: ⌘B kompiliert, ⌘R führt aus, ⌘↩ prüft.

Weitere Kürzel im Editor (wie in IntelliJ, auf dem Mac ⌘ statt Strg):

| Kürzel | Mac | Was passiert |
|---|---|---|
| Strg+Alt+L | ⌥⌘L | Code formatieren: Einrückung und Leerzeichen wie in IntelliJ |
| Strg+D | ⌘D | Zeile (oder Markierung) duplizieren |
| Strg+Y | ⌘⌫ | Zeile löschen |
| Alt+Shift+↑/↓ | ⌥⇧↑/↓ | Zeile verschieben |
| Strg+Shift+Enter | ⇧⌘↩ | Anweisung vervollständigen: fehlende `)` und `;` bzw. `{ }` ergänzen |
| Strg+/ | ⌘/ | Zeilen aus- bzw. einkommentieren |
| Tab / Shift+Tab | | Einrücken / ausrücken, mit Markierung für alle Zeilen |
| Strg+Z | ⌘Z | Rückgängig |

Klammern `( [ " '` schließen sich beim Tippen selbst, eine getippte schließende Klammer überschreibt die vorhandene, Enter nach `{` ergänzt die `}`.

**Autovervollständigung:** Wie in IntelliJ erscheinen beim Tippen Vorschläge, nach einem Punkt (`model.`, `JOptionPane.`) oder nach zwei Buchstaben (`setT…`). Mit ↑ ↓ wählst du, Enter oder Tab übernimmt, Esc schließt. Strg+Leertaste öffnet die Liste jederzeit (auf dem Mac ist Ctrl+Leertaste oft für die Eingabequelle belegt, dann einfach weitertippen). Vorgeschlagen werden Methoden und Konstanten der Swing- und Java-Klassen und deine eigenen Klassen und Variablen. Was in den Musterlösungen vorkommt, steht weiter oben.

**Zeilenvorschläge** (wie „Full Line Completion“ in IntelliJ): Während du tippst, erscheint der Rest der Zeile grau, zum Beispiel `setDefaultClose` → `Operation(JFrame.EXIT_ON_CLOSE);` oder `JButton b = ` → `new JButton();`. Tab oder → übernimmt, Esc verwirft, einfach weitertippen ignoriert ihn. Die Vorschläge kommen aus typischen Mustern, deinem eigenen Code und den Musterlösungen der anderen Aufgaben. Was nur in der Lösung der aktuellen Aufgabe steht, wird nie vorgeschlagen. Mit dem Schalter „Zeilenvorschläge“ oben kannst du sie zum Üben ausschalten.

**Live-Templates** (Kürzel tippen, dann Tab): `sout`, `soutv` (Variable ausgeben), `soutm` (Methodenname), `soutp` (Parameter), `souf`, `serr`, `psvm`/`main`, `fori`, `iter`, `itar`, `ifn`, `inn`, `psf`, `psfs`, `psfi`, `prsf`, `St`, `thr`, `lambda`.

**Postfix-Vervollständigung** (hinter einen Ausdruck tippen): `x.sout`, `x.var`, `x.if`, `x.not`, `x.null`, `x.nn`, `x.for`, `x.fori`, `x.return`, `x.par`, `x.cast`, `x.arg`, `x.try`. Beispiel: `model.getTotalTime().var` wird zu `String totalTime = model.getTotalTime();`.

**Auto-Imports:** Standardmäßig ergänzt der Trainer unsichtbar `javax.swing.*`, `java.awt.*`, `java.awt.event.*`,
`java.beans.*` und `java.util.*` (in IntelliJ macht das sonst Alt+Enter). Schalte den Haken aus, wenn du Imports selbst üben willst.

**Design:** Modernes Aussehen mit FlatLaf, Schriften Inter und JetBrains Mono. Unten links in der Seitenleiste schaltest du zwischen hellem und dunklem Design um (Standard: dunkel). IntelliJ lädt FlatLaf beim ersten Öffnen automatisch über Maven.

**Speichern:** Dein Code und dein Fortschritt werden automatisch im Benutzerordner unter `.swing-klausurtrainer` gespeichert.

## Für Änderungen an den Inhalten

Alle Inhalte liegen als Textdateien in `src/main/resources/content/`:

- `modules/m0.txt` … `m8.txt`: Erklärung (`@@lesson`, HTML) und Aufgaben (`@@task`)
- `exams/k22.txt` … `k24.txt`: Altklausuren mit Dateien und Teilaufgaben (`@@step`)

Eine Aufgabe sieht so aus:

```
@@task m0-1
@@title Eine Klasse schreiben
@@text
Aufgabentext (HTML)
@@check private boolean on
private\s+boolean\s+on\s*;
@@starter Lamp.java
// Ausgangscode
@@given Hilfsklasse.java
// Gegebene Datei, nur lesbar
@@solution Lamp.java
// Musterlösung
```

Jedes `@@check` hat eine Beschriftung und darunter einen regulären Ausdruck, der im Code (ohne Kommentare) vorkommen muss.

Nach einer Änderung **Inhalte prüfen (SelfTest)** ausführen: Es kompiliert jede Musterlösung und prüft sie gegen ihre eigenen Checks.
Das läuft auch automatisch bei jedem Push (GitHub Actions).

## Aufbau des Codes

Die App ist selbst eine Swing-Anwendung, du kannst also auch ihren Code als Beispiel lesen.

| Datei | Aufgabe |
|---|---|
| `trainer/App.java` | Startpunkt (`main`) |
| `trainer/ui/MainWindow.java` | Hauptfenster mit Baum links (`JTree`, `JSplitPane`) |
| `trainer/ui/WorkspacePanel.java` | Arbeitsbereich: Aufgabe, Editor-Tabs, Probleme, Konsole |
| `trainer/ui/Theme.java` | Farben, Schriften, Hell/Dunkel |
| `trainer/ui/CodeEditor.java` | Editor mit Zeilennummern, Farben und Fehlermarkierung |
| `trainer/ui/CompletionPopup.java` | Vorschlagsliste im Editor (Tasten, Einfügen) |
| `trainer/complete/LineSuggest.java` | Graue Zeilenvorschläge (Rest der Zeile) |
| `trainer/complete/Templates.java` | Live-Templates und Postfix-Vorlagen |
| `trainer/complete/Formatter.java` | Code formatieren (Einrückung, Leerzeichen) |
| `trainer/complete/Completion.java` | Sucht die Vorschläge: JDK-Klassen per Reflection, eigene Klassen, Variablen, Snippets |
| `trainer/compiler/JavaRunner.java` | Kompilieren mit `javax.tools.JavaCompiler` und Starten in einer eigenen JVM |
| `trainer/compiler/ErrorHelp.java` | Deutsche Erklärungen für typische Compiler-Fehler |
| `trainer/check/Checker.java` | Prüft die geforderten Bausteine |
| `trainer/content/Content.java` | Liest die Inhalte |
| `trainer/Progress.java` | Speichert Fortschritt und Code |
