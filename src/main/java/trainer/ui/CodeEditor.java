package trainer.ui;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Element;
import javax.swing.text.Highlighter;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import javax.swing.text.TabSet;
import javax.swing.text.TabStop;
import javax.swing.undo.CannotRedoException;
import javax.swing.undo.CannotUndoException;
import javax.swing.undo.CompoundEdit;
import javax.swing.undo.UndoManager;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ein kleiner Code-Editor: Zeilennummern, Farben für Java, automatisches Einrücken,
 * Tab = 4 Leerzeichen, Rückgängig (Strg+Z) und rote Markierung für Fehlerzeilen.
 * Dazu die Helfer aus IntelliJ: Klammern und Anführungszeichen schließen sich selbst, Code formatieren
 * (⌥⌘L / Strg+Alt+L), Zeile duplizieren (⌘D), löschen (⌘⌫ / Strg+Y), verschieben (⌥⇧↑↓)
 * und Anweisung vervollständigen (⇧⌘↩).
 */
public class CodeEditor extends JScrollPane {

    private static final Font FONT = Theme.mono(14);
    private static final Pattern TOKENS = Pattern.compile(
            "(//[^\n]*|/\\*[\\s\\S]*?(\\*/|$))|(\"(?:\\\\.|[^\"\\\\\n])*\"?|'(?:\\\\.|[^'\\\\\n])*'?)|(@\\w+)|\\b([A-Za-z_]\\w*)\\b|(\\b\\d+(\\.\\d+)?\\b)|(^\\s*#[^\n]*)",
            Pattern.MULTILINE);
    private static final Set<String> KEYWORDS = Set.of(("abstract boolean break byte case catch char class continue default do double else enum "
            + "extends final finally float for if implements import instanceof int interface long new null package private protected public "
            + "return short static super switch this throw throws true false try void while var record").split(" "));

    private final JTextPane text = new JTextPane() {
        @Override
        public boolean getScrollableTracksViewportWidth() {
            // kein Zeilenumbruch: lange Zeilen scrollen horizontal
            return getUI().getPreferredSize(this).width <= getParent().getSize().width;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            paintGhost(g);
        }
    };
    /** Grauer Zeilenvorschlag am Cursor (null = keiner). */
    private String ghost;
    private int ghostPos = -1;
    private String taskId;
    private CompletionPopup popup;
    private final Timer ghostTimer = new Timer(120, e -> updateGhost());
    private final StyledDocument doc = text.getStyledDocument();
    private final UndoManager undo = new UndoManager();
    private CompoundEdit group;
    private final Timer recolor = new Timer(150, e -> highlight());
    private final Set<Integer> errorLines = new HashSet<>();
    private final Gutter gutter = new Gutter();
    private final boolean java;

    private final SimpleAttributeSet plain = style(Theme.plain, false, false);
    private final SimpleAttributeSet keyword = style(Theme.keyword, true, false);
    private final SimpleAttributeSet string = style(Theme.string, false, false);
    private final SimpleAttributeSet comment = style(Theme.comment, false, true);
    private final SimpleAttributeSet annotation = style(Theme.annotation, false, false);
    private final SimpleAttributeSet type = style(Theme.type, false, false);
    private final SimpleAttributeSet number = style(Theme.number, false, false);

    public CodeEditor(String content, boolean editable, boolean java) {
        this.java = java;
        setViewportView(text);
        setRowHeaderView(gutter);
        setBorder(BorderFactory.createEmptyBorder());
        text.setFont(FONT);
        text.setMargin(new java.awt.Insets(6, 10, 6, 10));
        text.setCaretColor(Theme.fg);
        text.setSelectionColor(Theme.dark ? new Color(0x214283) : new Color(0xcfe0ff));
        text.setSelectedTextColor(null);
        text.setEditable(editable);
        if (!editable) {
            text.setBackground(Theme.readOnlyBg);
        } else {
            text.setBackground(Theme.editorBg);
        }
        setTabs();
        text.setText(content);
        text.setCaretPosition(0);
        highlight();
        recolor.setRepeats(false);
        doc.addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                changed();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                changed();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                // nur Farben
            }
        });
        doc.addUndoableEditListener(e -> {
            if (e.getEdit() instanceof AbstractDocument.DefaultDocumentEvent de
                    && de.getType() == DocumentEvent.EventType.CHANGE) {
                return; // Farbänderungen nicht rückgängig machen
            }
            if (group != null) {
                group.addEdit(e.getEdit());
            } else {
                undo.addEdit(e.getEdit());
            }
        });
        installKeys();
    }

    /** Schaltet die Autovervollständigung ein. files liefert den Code aller Dateien der Aufgabe. */
    public void enableCompletion(java.util.function.Supplier<java.util.List<String>> files, String taskId) {
        if (!text.isEditable()) {
            return;
        }
        this.taskId = taskId;
        popup = new CompletionPopup(text, files);
        ghostTimer.setRepeats(false);
        doc.addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                clearGhost();
                ghostTimer.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                clearGhost();
                ghostTimer.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                // nur Farben
            }
        });
        text.addCaretListener(e -> {
            if (ghost != null && e.getDot() != ghostPos) {
                clearGhost();
            }
        });
        text.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                clearGhost();
            }
        });
    }

    /* ------------------------------------------------------------ Zeilenvorschlag */

    private void updateGhost() {
        if (!text.hasFocus() || text.getSelectionStart() != text.getSelectionEnd()) {
            return;
        }
        int pos = text.getCaretPosition();
        String s = getText();
        String g = trainer.complete.LineSuggest.suggest(s, Math.min(pos, s.length()), taskId);
        if (g != null) {
            ghost = g;
            ghostPos = pos;
            text.repaint();
        }
    }

    private void clearGhost() {
        if (ghost != null) {
            ghost = null;
            ghostPos = -1;
            text.repaint();
        }
    }

    private boolean ghostShown() {
        return ghost != null && ghostPos == text.getCaretPosition();
    }

    /** Tab oder →: Zeilenvorschlag übernehmen. */
    private boolean acceptGhost() {
        if (ghost == null || ghostPos != text.getCaretPosition()) {
            return false;
        }
        String g = ghost;
        int pos = ghostPos;
        clearGhost();
        if (popup != null) {
            popup.hide();
        }
        try {
            doc.insertString(pos, g, null);
            text.setCaretPosition(pos + g.length());
            return true;
        } catch (BadLocationException e) {
            return false;
        }
    }

    private void paintGhost(Graphics g) {
        if (!ghostShown()) {
            return;
        }
        try {
            Rectangle r = text.modelToView2D(ghostPos).getBounds();
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setFont(FONT.deriveFont(Font.ITALIC));
            g2.setColor(Theme.comment);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(ghost, r.x + 1, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        } catch (BadLocationException ignored) {
            // egal
        }
    }

    public JTextPane textPane() {
        return text;
    }

    public String getText() {
        return text.getText().replace("\r\n", "\n");
    }

    public void setText(String s) {
        text.setText(s);
        text.setCaretPosition(0);
        undo.discardAllEdits();
        highlight();
    }

    public void addChangeListener(Runnable r) {
        doc.addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                r.run();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                r.run();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                // nur Farben
            }
        });
    }

    /** Markiert Zeilen (ab 1) rot. Leere Menge entfernt alle Markierungen. */
    public void markErrors(Set<Integer> lines) {
        errorLines.clear();
        errorLines.addAll(lines);
        Highlighter h = text.getHighlighter();
        h.removeAllHighlights();
        Element root = doc.getDefaultRootElement();
        for (int line : lines) {
            if (line >= 1 && line <= root.getElementCount()) {
                Element el = root.getElement(line - 1);
                try {
                    h.addHighlight(el.getStartOffset(), Math.max(el.getStartOffset(), el.getEndOffset() - 1), new LinePainter());
                } catch (BadLocationException ignored) {
                    // Zeile gibt es nicht mehr
                }
            }
        }
        gutter.repaint();
        text.repaint();
    }

    /** Setzt den Cursor in Zeile/Spalte (ab 1) und scrollt dorthin. */
    public void goTo(long line, long column) {
        Element root = doc.getDefaultRootElement();
        int l = (int) Math.max(1, Math.min(line, root.getElementCount()));
        Element el = root.getElement(l - 1);
        int pos = (int) Math.min(el.getEndOffset() - 1, el.getStartOffset() + Math.max(0, column - 1));
        text.requestFocusInWindow();
        text.setCaretPosition(pos);
        try {
            Rectangle r = text.modelToView2D(pos).getBounds();
            r.grow(0, 60);
            text.scrollRectToVisible(r);
        } catch (BadLocationException ignored) {
            // egal
        }
    }

    private void changed() {
        recolor.restart();
        if (!errorLines.isEmpty()) {
            SwingUtilities.invokeLater(() -> markErrors(Set.of()));
        }
        gutter.revalidate();
        gutter.repaint();
    }

    private void setTabs() {
        FontMetrics fm = text.getFontMetrics(FONT);
        int w = fm.charWidth(' ') * 4;
        TabStop[] stops = new TabStop[40];
        for (int i = 0; i < stops.length; i++) {
            stops[i] = new TabStop((i + 1) * w);
        }
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setTabSet(a, new TabSet(stops));
        doc.setParagraphAttributes(0, doc.getLength(), a, false);
    }

    private static SimpleAttributeSet style(Color c, boolean bold, boolean italic) {
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setForeground(a, c);
        StyleConstants.setBold(a, bold);
        StyleConstants.setItalic(a, italic);
        StyleConstants.setFontFamily(a, FONT.getFamily());
        StyleConstants.setFontSize(a, FONT.getSize());
        return a;
    }

    private void highlight() {
        String s;
        try {
            s = doc.getText(0, doc.getLength());
        } catch (BadLocationException e) {
            return;
        }
        doc.setCharacterAttributes(0, s.length(), plain, true);
        Matcher m = TOKENS.matcher(s);
        while (m.find()) {
            SimpleAttributeSet a = null;
            if (m.group(1) != null) {
                a = comment;
            } else if (m.group(3) != null) {
                a = string;
            } else if (m.group(4) != null) {
                a = annotation;
            } else if (m.group(5) != null) {
                String id = m.group(5);
                if (KEYWORDS.contains(id)) {
                    a = keyword;
                } else if (Character.isUpperCase(id.charAt(0))) {
                    a = type;
                }
            } else if (m.group(6) != null) {
                a = number;
            } else if (m.group(8) != null && !java) {
                a = comment;
            }
            if (a != null) {
                doc.setCharacterAttributes(m.start(), m.end() - m.start(), a, true);
            }
        }
    }

    private void installKeys() {
        int menu = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_Z, menu), "undo", () -> {
            try {
                if (undo.canUndo()) {
                    undo.undo();
                }
            } catch (CannotUndoException ignored) {
                // nichts mehr da
            }
        });
        Runnable redo = () -> {
            try {
                if (undo.canRedo()) {
                    undo.redo();
                }
            } catch (CannotRedoException ignored) {
                // nichts mehr da
            }
        };
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_Y, menu), "redo", redo);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_Z, menu | InputEvent.SHIFT_DOWN_MASK), "redo2", redo);
        if (!text.isEditable()) {
            return;
        }
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, 0), "indent", this::indent);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_TAB, InputEvent.SHIFT_DOWN_MASK), "outdent", () -> grouped(this::outdent));
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "newline", this::newline);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_SLASH, menu), "comment", () -> grouped(this::toggleComment));
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_L, menu | InputEvent.ALT_DOWN_MASK), "format", this::reformat);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_D, menu), "duplicate", () -> grouped(this::duplicate));
        bind(Keys.MAC ? KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, menu) : KeyStroke.getKeyStroke(KeyEvent.VK_Y, menu),
                "deleteLine", () -> grouped(this::deleteLine));
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_UP, InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK), "lineUp", () -> grouped(() -> moveLines(-1)));
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK), "lineDown", () -> grouped(() -> moveLines(1)));
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, menu | InputEvent.SHIFT_DOWN_MASK), "completeStatement", () -> grouped(this::completeStatement));
        text.addKeyListener(new KeyAdapter() {
            @Override
            public void keyTyped(KeyEvent e) {
                if (!e.isControlDown() && !e.isMetaDown() && typed(e.getKeyChar())) {
                    e.consume();
                }
            }

            @Override
            public void keyPressed(KeyEvent e) {
                int k = e.getKeyCode();
                if (k == KeyEvent.VK_BACK_SPACE && e.getModifiersEx() == 0 && deletePair()) {
                    e.consume();
                } else if (e.getModifiersEx() == 0 && (k == KeyEvent.VK_TAB && ghostShown()
                        || k == KeyEvent.VK_RIGHT && ghost != null) && acceptGhost()) {
                    e.consume();
                } else if (k == KeyEvent.VK_ESCAPE) {
                    clearGhost();
                }
            }
        });
    }

    /** Fasst mehrere Änderungen zu einem Schritt für Rückgängig zusammen. */
    private void grouped(Runnable r) {
        if (group != null) {
            r.run();
            return;
        }
        group = new CompoundEdit();
        try {
            r.run();
        } finally {
            CompoundEdit g = group;
            group = null;
            g.end();
            undo.addEdit(g);
        }
    }

    private char charAt(int pos) {
        try {
            return pos >= 0 && pos < doc.getLength() ? doc.getText(pos, 1).charAt(0) : 0;
        } catch (BadLocationException e) {
            return 0;
        }
    }

    private String lineBefore(int pos) throws BadLocationException {
        Element root = doc.getDefaultRootElement();
        Element line = root.getElement(root.getElementIndex(pos));
        return doc.getText(line.getStartOffset(), pos - line.getStartOffset());
    }

    /** 0 = Code, 1 = in "…", 2 = in '…', 3 = Kommentar (grob, nur die Zeile bis zum Cursor). */
    private static int state(String line) {
        int st = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (st == 0) {
                if (c == '"') {
                    st = 1;
                } else if (c == '\'') {
                    st = 2;
                } else if (c == '/' && i + 1 < line.length() && line.charAt(i + 1) == '/') {
                    return 3;
                }
            } else if (c == '\\') {
                i++;
            } else if ((st == 1 && c == '"') || (st == 2 && c == '\'')) {
                st = 0;
            }
        }
        return st == 0 && line.trim().startsWith("*") ? 3 : st;
    }

    /** Klammern und Anführungszeichen automatisch schließen bzw. überschreiben. */
    private boolean typed(char c) {
        if ("([)]}\"'".indexOf(c) < 0) {
            return false;
        }
        try {
            int pos = text.getSelectionStart();
            String sel = text.getSelectedText();
            int st = state(lineBefore(pos));
            char next = charAt(pos);
            char prev = charAt(pos - 1);
            boolean hasSel = sel != null && !sel.isEmpty();
            switch (c) {
                case '(', '[' -> {
                    String close = c == '(' ? ")" : "]";
                    if (hasSel) {
                        grouped(() -> text.replaceSelection(c + sel + close));
                        return true;
                    }
                    if (st == 0 && (next == 0 || Character.isWhitespace(next) || ")]};,.".indexOf(next) >= 0)) {
                        text.replaceSelection(c + close);
                        text.setCaretPosition(pos + 1);
                        return true;
                    }
                    return false;
                }
                case ')', ']' -> {
                    if (!hasSel && st == 0 && next == c) {
                        text.setCaretPosition(pos + 1);
                        return true;
                    }
                    return false;
                }
                case '}' -> {
                    if (hasSel || st != 0) {
                        return false;
                    }
                    if (next == '}') {
                        text.setCaretPosition(pos + 1);
                        return true;
                    }
                    String before = lineBefore(pos);
                    if (before.isBlank() && before.length() >= 4) {
                        // schließende Klammer eine Stufe nach links
                        grouped(() -> {
                            try {
                                doc.remove(pos - 4, 4);
                                doc.insertString(pos - 4, "}", null);
                            } catch (BadLocationException ignored) {
                                // egal
                            }
                        });
                        return true;
                    }
                    return false;
                }
                default -> { // " oder '
                    if (hasSel) {
                        grouped(() -> text.replaceSelection(c + sel + c));
                        return true;
                    }
                    int inside = c == '"' ? 1 : 2;
                    if (st == inside && next == c) {
                        text.setCaretPosition(pos + 1);
                        return true;
                    }
                    if (st != 0 || Character.isJavaIdentifierPart(prev)) {
                        return false;
                    }
                    if (next == 0 || Character.isWhitespace(next) || ")]};,".indexOf(next) >= 0) {
                        text.replaceSelection("" + c + c);
                        text.setCaretPosition(pos + 1);
                        return true;
                    }
                    return false;
                }
            }
        } catch (BadLocationException e) {
            return false;
        }
    }

    /** Rücktaste zwischen () [] {} "" '' löscht beide Zeichen. */
    private boolean deletePair() {
        int pos = text.getCaretPosition();
        if (text.getSelectionStart() != text.getSelectionEnd() || pos == 0) {
            return false;
        }
        String pair = "" + charAt(pos - 1) + charAt(pos);
        if (!pair.equals("()") && !pair.equals("[]") && !pair.equals("{}") && !pair.equals("\"\"") && !pair.equals("''")) {
            return false;
        }
        try {
            doc.remove(pos - 1, 2);
            return true;
        } catch (BadLocationException e) {
            return false;
        }
    }

    /** Tab: ohne Markierung 4 Leerzeichen, mit Markierung über mehrere Zeilen alle Zeilen einrücken. */
    private void indent() {
        Element root = doc.getDefaultRootElement();
        int a = text.getSelectionStart();
        int b = text.getSelectionEnd();
        int first = root.getElementIndex(a);
        int last = root.getElementIndex(Math.max(a, b - 1));
        if (a == b || first == last && !(a == root.getElement(first).getStartOffset() && b >= root.getElement(first).getEndOffset() - 1)) {
            text.replaceSelection("    ");
            return;
        }
        grouped(() -> {
            try {
                for (int i = last; i >= first; i--) {
                    doc.insertString(root.getElement(i).getStartOffset(), "    ", null);
                }
            } catch (BadLocationException ignored) {
                // egal
            }
        });
        text.select(root.getElement(first).getStartOffset(), root.getElement(last).getEndOffset() - 1);
    }

    /** ⌥⌘L / Strg+Alt+L: ganzen Code formatieren wie in IntelliJ. */
    private void reformat() {
        String old = getText();
        String neu = trainer.complete.Formatter.format(old);
        if (neu.equals(old)) {
            return;
        }
        // Cursor merken: Zeile und wie viele Nicht-Leerzeichen davor in der Zeile stehen
        int pos = text.getCaretPosition();
        Element root = doc.getDefaultRootElement();
        int lineNo = root.getElementIndex(pos);
        int chars = 0;
        try {
            chars = lineBefore(pos).replaceAll("\\s", "").length();
        } catch (BadLocationException ignored) {
            // egal
        }
        grouped(() -> {
            try {
                ((AbstractDocument) doc).replace(0, doc.getLength(), neu, null);
            } catch (BadLocationException ignored) {
                // egal
            }
        });
        highlight();
        setTabs();
        Element line = root.getElement(Math.min(lineNo, root.getElementCount() - 1));
        try {
            String s = doc.getText(line.getStartOffset(), line.getEndOffset() - 1 - line.getStartOffset());
            int i = 0;
            int seen = 0;
            while (i < s.length() && (seen < chars || Character.isWhitespace(s.charAt(i)) && chars == 0)) {
                if (!Character.isWhitespace(s.charAt(i))) {
                    seen++;
                }
                i++;
            }
            text.setCaretPosition(line.getStartOffset() + i);
        } catch (BadLocationException ignored) {
            // egal
        }
    }

    /** Zeilen der Markierung (oder die Zeile des Cursors): {Start, Ende inkl. Zeilenumbruch}. */
    private int[] selectedLines() {
        Element root = doc.getDefaultRootElement();
        int a = text.getSelectionStart();
        int b = text.getSelectionEnd();
        Element first = root.getElement(root.getElementIndex(a));
        Element last = root.getElement(root.getElementIndex(b > a ? b - 1 : b));
        return new int[]{first.getStartOffset(), Math.min(last.getEndOffset(), doc.getLength() + 1)};
    }

    /** ⌘D: Markierung bzw. Zeile duplizieren. */
    private void duplicate() {
        try {
            int a = text.getSelectionStart();
            int b = text.getSelectionEnd();
            if (a != b) {
                String sel = doc.getText(a, b - a);
                doc.insertString(b, sel, null);
                text.select(b, b + sel.length());
                return;
            }
            int[] l = selectedLines();
            int end = Math.min(l[1], doc.getLength());
            String s = doc.getText(l[0], end - l[0]);
            if (!s.endsWith("\n")) {
                s = "\n" + s;
                doc.insertString(end, s, null);
            } else {
                doc.insertString(end, s, null);
            }
            text.setCaretPosition(Math.min(doc.getLength(), a + s.length()));
        } catch (BadLocationException ignored) {
            // egal
        }
    }

    /** ⌘⌫ / Strg+Y: Zeile löschen. */
    private void deleteLine() {
        try {
            int[] l = selectedLines();
            int end = Math.min(l[1], doc.getLength());
            int start = l[0];
            if (end == doc.getLength() && start > 0 && !doc.getText(start, end - start).endsWith("\n")) {
                start--; // letzte Zeile: Zeilenumbruch davor mitnehmen
            }
            doc.remove(start, end - start);
            text.setCaretPosition(Math.min(start, doc.getLength()));
        } catch (BadLocationException ignored) {
            // egal
        }
    }

    /** ⌥⇧↑ / ⌥⇧↓: Zeile(n) verschieben. */
    private void moveLines(int dir) {
        try {
            Element root = doc.getDefaultRootElement();
            String all = getText() + "\n";
            int a = text.getSelectionStart();
            int b = text.getSelectionEnd();
            int first = root.getElementIndex(a);
            int last = root.getElementIndex(b > a ? b - 1 : b);
            if (dir < 0 && first == 0 || dir > 0 && last >= root.getElementCount() - 1) {
                return;
            }
            String[] lines = all.substring(0, all.length() - 1).split("\n", -1);
            List<String> l = new ArrayList<>(Arrays.asList(lines));
            int caretOff = a - root.getElement(first).getStartOffset();
            if (dir < 0) {
                l.add(last, l.remove(first - 1));
            } else {
                l.add(first, l.remove(last + 1));
            }
            ((AbstractDocument) doc).replace(0, doc.getLength(), String.join("\n", l), null);
            Element nf = root.getElement(first + dir);
            text.setCaretPosition(Math.min(doc.getLength(), nf.getStartOffset() + caretOff));
            highlight();
        } catch (BadLocationException ignored) {
            // egal
        }
    }

    /** ⇧⌘↩: Anweisung abschließen (; oder { } ergänzen) und in die nächste Zeile springen. */
    private void completeStatement() {
        try {
            Element root = doc.getDefaultRootElement();
            Element line = root.getElement(root.getElementIndex(text.getCaretPosition()));
            int end = line.getEndOffset() - 1;
            String s = doc.getText(line.getStartOffset(), end - line.getStartOffset());
            String code = s.replaceAll("//.*$", "").stripTrailing();
            String indent = s.replaceAll("^(\\s*).*$", "$1");
            // fehlende schließende Klammern ergänzen
            int open = 0;
            for (char c : code.replaceAll("\"(?:\\\\.|[^\"\\\\])*\"", "").toCharArray()) {
                open += c == '(' ? 1 : c == ')' ? -1 : 0;
            }
            int codeEnd = line.getStartOffset() + code.length();
            String add = ")".repeat(Math.max(0, open));
            String full = code.trim() + add;
            if (full.isEmpty() || full.endsWith(";") || full.endsWith("}")) {
                text.setCaretPosition(end);
                newline();
                return;
            }
            if (full.endsWith("{")) {
                text.setCaretPosition(end);
                newline();
                return;
            }
            String head = full.replaceFirst("^}\\s*", "");
            boolean block = head.matches("(if|for|while|switch|catch|synchronized|else if)\\b.*\\)")
                    || head.equals("else") || head.equals("try") || head.equals("do") || head.equals("finally")
                    || full.matches("(?:[\\w<>\\[\\],]+\\s+)+\\w+\\s*\\([^;]*\\)(\\s*throws.*)?")
                    && !full.contains("=") && !full.matches("(return|throw|new|yield)\\b.*");
            if (block) {
                doc.insertString(codeEnd, add + " {\n" + indent + "    \n" + indent + "}", null);
                text.setCaretPosition(codeEnd + add.length() + 3 + indent.length() + 4);
            } else {
                doc.insertString(codeEnd, add + ";", null);
                text.setCaretPosition(line.getEndOffset() - 1);
                newline();
            }
        } catch (BadLocationException ignored) {
            // egal
        }
    }

    private void bind(KeyStroke ks, String name, Runnable r) {
        text.getInputMap(JComponent.WHEN_FOCUSED).put(ks, name);
        text.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
    }

    /** Enter: neue Zeile mit gleicher Einrückung, nach { eine Stufe mehr. */
    private void newline() {
        try {
            int pos = text.getCaretPosition();
            Element root = doc.getDefaultRootElement();
            Element line = root.getElement(root.getElementIndex(pos));
            String before = doc.getText(line.getStartOffset(), pos - line.getStartOffset());
            String after = doc.getText(pos, Math.max(0, line.getEndOffset() - 1 - pos));
            String indent = before.replaceAll("^(\\s*).*$", "$1");
            if (before.trim().endsWith("{")) {
                if (after.trim().startsWith("}") || after.isBlank() && unclosedBraces() > 0) {
                    String close = after.trim().startsWith("}") ? "" : "}";
                    grouped(() -> text.replaceSelection("\n" + indent + "    \n" + indent + close));
                    text.setCaretPosition(pos + 1 + indent.length() + 4);
                } else {
                    text.replaceSelection("\n" + indent + "    ");
                }
            } else {
                text.replaceSelection("\n" + indent);
            }
        } catch (BadLocationException e) {
            text.replaceSelection("\n");
        }
    }

    /** Wie viele { mehr als } im Code stehen (Strings, Zeichen und Kommentare zählen nicht). */
    private int unclosedBraces() {
        String code = getText().replaceAll("//[^\n]*|/\\*[\\s\\S]*?\\*/|\"(?:\\\\.|[^\"\\\\\n])*\"|'(?:\\\\.|[^'\\\\\n])*'", "");
        int n = 0;
        for (char c : code.toCharArray()) {
            n += c == '{' ? 1 : c == '}' ? -1 : 0;
        }
        return n;
    }

    /** Shift+Tab: Zeile bzw. alle markierten Zeilen eine Stufe ausrücken. */
    private void outdent() {
        try {
            Element root = doc.getDefaultRootElement();
            int a = text.getSelectionStart();
            int b = text.getSelectionEnd();
            int first = root.getElementIndex(a);
            int last = root.getElementIndex(b > a ? b - 1 : b);
            for (int i = last; i >= first; i--) {
                Element line = root.getElement(i);
                int start = line.getStartOffset();
                String s = doc.getText(start, Math.min(4, line.getEndOffset() - start));
                int n = 0;
                while (n < s.length() && s.charAt(n) == ' ') {
                    n++;
                }
                if (n > 0) {
                    doc.remove(start, n);
                }
            }
        } catch (BadLocationException ignored) {
            // egal
        }
    }

    /** Strg+/ : markierte Zeilen aus- bzw. einkommentieren. */
    private void toggleComment() {
        try {
            Element root = doc.getDefaultRootElement();
            int first = root.getElementIndex(text.getSelectionStart());
            int last = root.getElementIndex(Math.max(text.getSelectionStart(), text.getSelectionEnd() - 1));
            boolean allCommented = true;
            for (int i = first; i <= last; i++) {
                Element el = root.getElement(i);
                if (!doc.getText(el.getStartOffset(), el.getEndOffset() - el.getStartOffset()).trim().startsWith("//")) {
                    allCommented = false;
                }
            }
            for (int i = last; i >= first; i--) {
                Element el = root.getElement(i);
                String s = doc.getText(el.getStartOffset(), el.getEndOffset() - el.getStartOffset());
                if (allCommented) {
                    int at = s.indexOf("//");
                    doc.remove(el.getStartOffset() + at, s.startsWith("// ", at) ? 3 : 2);
                } else {
                    int at = s.length() - s.stripLeading().length();
                    doc.insertString(el.getStartOffset() + Math.min(at, s.length() - 1), "// ", null);
                }
            }
        } catch (BadLocationException ignored) {
            // egal
        }
    }

    private class LinePainter extends DefaultHighlighter.DefaultHighlightPainter {
        LinePainter() {
            super(Theme.errorLine);
        }

        @Override
        public void paint(Graphics g, int p0, int p1, java.awt.Shape bounds, javax.swing.text.JTextComponent c) {
            try {
                Rectangle r = c.modelToView2D(p0).getBounds();
                g.setColor(Theme.errorLine);
                g.fillRect(0, r.y, c.getWidth(), r.height);
            } catch (BadLocationException ignored) {
                // egal
            }
        }
    }

    /** Linker Rand mit Zeilennummern; Fehlerzeilen rot. */
    private class Gutter extends JComponent {
        Gutter() {
            setFont(FONT.deriveFont(12f));
        }

        @Override
        public Dimension getPreferredSize() {
            int lines = doc.getDefaultRootElement().getElementCount();
            int digits = Math.max(3, String.valueOf(lines).length());
            FontMetrics fm = getFontMetrics(getFont());
            return new Dimension(fm.charWidth('0') * digits + 16, text.getPreferredSize().height);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Rectangle clip = g.getClipBounds();
            g.setColor(text.isEditable() ? Theme.gutterBg : Theme.readOnlyBg);
            g.fillRect(clip.x, clip.y, clip.width, clip.height);
            FontMetrics fm = g.getFontMetrics();
            Element root = doc.getDefaultRootElement();
            for (int i = 0; i < root.getElementCount(); i++) {
                try {
                    Rectangle r = text.modelToView2D(root.getElement(i).getStartOffset()).getBounds();
                    if (r.y + r.height < clip.y || r.y > clip.y + clip.height) {
                        continue;
                    }
                    String num = String.valueOf(i + 1);
                    boolean err = errorLines.contains(i + 1);
                    if (err) {
                        g.setColor(Theme.err);
                        g.fillOval(3, r.y + r.height / 2 - 3, 6, 6);
                    }
                    g.setColor(err ? Theme.err : Theme.gutterFg);
                    int y = r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2;
                    g.drawString(num, getWidth() - 6 - fm.stringWidth(num), y);
                } catch (BadLocationException ignored) {
                    // egal
                }
            }
        }
    }
}
