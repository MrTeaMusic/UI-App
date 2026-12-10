package trainer.complete;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/**
 * "Code formatieren" wie in IntelliJ (⌥⌘L bzw. Strg+Alt+L): rückt jede Zeile nach den Klammern ein
 * (4 Leerzeichen, Fortsetzungszeilen 8) und setzt Leerzeichen um Operatoren, nach Kommas und vor {.
 * Strings und Kommentare bleiben unverändert.
 */
public final class Formatter {

    private static final String INDENT = "    ";
    private static final Set<String> KEYWORDS = Set.of("abstract", "boolean", "break", "byte", "case", "catch", "char",
            "class", "continue", "default", "do", "double", "else", "enum", "extends", "final", "finally", "float", "for",
            "if", "implements", "import", "instanceof", "int", "interface", "long", "new", "package", "private",
            "protected", "public", "return", "short", "static", "switch", "synchronized", "throw", "throws", "try",
            "void", "while", "assert", "yield");
    /** Wörter, nach denen ein ( mit Leerzeichen kommt. */
    private static final Set<String> SPACE_BEFORE_PAREN = Set.of("if", "for", "while", "switch", "catch", "synchronized", "try");
    /** Wörter, die wie ein Wert wirken (danach ist - ein Rechenzeichen). */
    private static final Set<String> VALUE_WORDS = Set.of("this", "super", "true", "false", "null");
    private static final String[] OPS = {">>>=", "<<=", ">>=", ">>>", "==", "!=", "<=", ">=", "&&", "||", "+=", "-=",
            "*=", "/=", "%=", "&=", "|=", "^=", "->", "++", "--", "::", "=", "+", "-", "*", "/", "%", "<", ">", "!", "~",
            "?", ":", "&", "|", "^"};
    private static final Set<String> ALWAYS_SPACED = Set.of(">>>=", "<<=", ">>=", "==", "!=", "<=", ">=", "&&", "||",
            "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "->", "=");

    private Formatter() {
    }

    private enum T { WORD, STRING, COMMENT, OP, PUNCT }

    private record Tok(T type, String text, boolean spaceBefore) { }

    /** Formatiert den ganzen Code. */
    public static String format(String src) {
        String[] lines = src.replace("\r\n", "\n").split("\n", -1);
        List<String> out = new ArrayList<>();
        int depth = 0;
        int parens = 0;
        boolean inBlockComment = false;
        boolean pendingSwitch = false;
        Deque<int[]> blocks = new ArrayDeque<>(); // pro offener {: {ist switch, case gesehen, Klammern davor}
        int blank = 0;
        for (String line : lines) {
            String t = line.strip();
            if (inBlockComment) {
                out.add(INDENT.repeat(depth) + (t.startsWith("*") ? " " + t : t));
                if (t.contains("*/")) {
                    inBlockComment = false;
                }
                continue;
            }
            if (t.isEmpty()) {
                if (++blank <= 2) {
                    out.add("");
                }
                continue;
            }
            blank = 0;
            List<Tok> toks = tokenize(t);
            String code = rebuild(toks);

            // Einrückung dieser Zeile
            int level = depth;
            for (int i = 0; i < code.length() && (code.charAt(i) == '}' || code.charAt(i) == ')'); i++) {
                if (code.charAt(i) == '}') {
                    level--;
                }
            }
            int[] top = blocks.peek();
            if (top != null && top[0] == 1 && code.charAt(0) != '}') {
                if (code.matches("(case\\b|default\\s*[:\\-]).*")) {
                    top[1] = 1;
                } else if (top[1] == 1) {
                    level++;
                }
            }
            Tok first = toks.get(0);
            if (parens > 0 && code.charAt(0) != ')' && code.charAt(0) != '}') {
                level += 2;
            } else if (code.startsWith(".") || first.type == T.OP && !first.text.equals("++")
                    && !first.text.equals("--") && !first.text.equals("!")) {
                level += 2;
            }
            out.add(INDENT.repeat(Math.max(0, level)) + code);

            // Klammern zählen
            for (Tok k : toks) {
                if (k.type == T.COMMENT && k.text.startsWith("/*") && !k.text.endsWith("*/")) {
                    inBlockComment = true;
                }
                if (k.type == T.WORD && k.text.equals("switch")) {
                    pendingSwitch = true;
                }
                if (k.type != T.PUNCT) {
                    continue;
                }
                switch (k.text) {
                    case "{" -> {
                        depth++;
                        blocks.push(new int[]{pendingSwitch ? 1 : 0, 0, parens});
                        parens = 0;
                        pendingSwitch = false;
                    }
                    case "}" -> {
                        depth = Math.max(0, depth - 1);
                        if (!blocks.isEmpty()) {
                            parens = blocks.pop()[2];
                        }
                    }
                    case "(" -> parens++;
                    case ")" -> parens = Math.max(0, parens - 1);
                    default -> {
                    }
                }
            }
        }
        return String.join("\n", out);
    }

    /* ------------------------------------------------------------ Zerlegen */

    private static List<Tok> tokenize(String s) {
        List<Tok> out = new ArrayList<>();
        int i = 0;
        boolean space = false;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) {
                space = true;
                i++;
                continue;
            }
            int j;
            T type;
            if (s.startsWith("//", i)) {
                j = s.length();
                type = T.COMMENT;
            } else if (s.startsWith("/*", i)) {
                int end = s.indexOf("*/", i + 2);
                j = end < 0 ? s.length() : end + 2;
                type = T.COMMENT;
            } else if (c == '"' || c == '\'') {
                j = i + 1;
                while (j < s.length() && s.charAt(j) != c) {
                    j += s.charAt(j) == '\\' ? 2 : 1;
                }
                j = Math.min(s.length(), j + 1);
                type = T.STRING;
            } else if (Character.isJavaIdentifierPart(c)) {
                j = i;
                while (j < s.length() && (Character.isJavaIdentifierPart(s.charAt(j))
                        || (Character.isDigit(c) && s.charAt(j) == '.'))) {
                    j++;
                }
                type = T.WORD;
            } else {
                String op = null;
                for (String o : OPS) {
                    if (s.startsWith(o, i)) {
                        op = o;
                        break;
                    }
                }
                if (op != null) {
                    j = i + op.length();
                    type = T.OP;
                } else {
                    j = i + 1;
                    type = T.PUNCT;
                }
            }
            out.add(new Tok(type, s.substring(i, j), space));
            space = false;
            i = j;
        }
        return out;
    }

    /* ------------------------------------------------------------ Leerzeichen setzen */

    private static String rebuild(List<Tok> toks) {
        StringBuilder sb = new StringBuilder();
        boolean[] spaced = new boolean[toks.size()]; // Operator mit Leerzeichen rundherum
        boolean[] unary = new boolean[toks.size()];
        boolean[] generic = new boolean[toks.size()];
        boolean[] init = new boolean[toks.size()]; // { } eines Array-Initialisierers wie {1, 2, 3}
        Deque<Boolean> braces = new ArrayDeque<>();
        int ternary = 0;
        int genericDepth = 0;
        int forParen = -1; // Klammertiefe des for-Kopfes
        int paren = 0;
        boolean isCase = !toks.isEmpty() && (toks.get(0).text.equals("case") || toks.get(0).text.equals("default"));
        for (int i = 0; i < toks.size(); i++) {
            Tok k = toks.get(i);
            Tok prev = i > 0 ? toks.get(i - 1) : null;
            Tok next = i + 1 < toks.size() ? toks.get(i + 1) : null;
            if (k.type == T.PUNCT) {
                if (k.text.equals("{")) {
                    init[i] = prev != null && (prev.text.equals("=") || prev.text.equals("]") || prev.text.equals(",")
                            || prev.text.equals("{") && init[i - 1]);
                    braces.push(init[i]);
                } else if (k.text.equals("}")) {
                    init[i] = !braces.isEmpty() && braces.pop();
                } else if (k.text.equals("(")) {
                    paren++;
                    if (prev != null && prev.text.equals("for")) {
                        forParen = paren;
                    }
                } else if (k.text.equals(")")) {
                    if (paren == forParen) {
                        forParen = -1;
                    }
                    paren--;
                }
                continue;
            }
            if (k.type != T.OP) {
                continue;
            }
            boolean operandBefore = isOperand(prev);
            switch (k.text) {
                case "+", "-", "*", "/", "%", "&", "|", "^" -> {
                    if (operandBefore && !(prev.type == T.WORD && prev.text.matches("\\d.*[eE]"))) {
                        spaced[i] = true;
                    } else if (!k.text.equals("*") && !k.text.equals("&")) {
                        unary[i] = true;
                    }
                }
                case "!", "~" -> unary[i] = true;
                case "?" -> {
                    if (operandBefore && genericDepth <= 0) {
                        spaced[i] = true;
                        ternary++;
                    }
                }
                case ":" -> {
                    if (ternary > 0) {
                        spaced[i] = true;
                        ternary--;
                    } else if (forParen > 0 && !isCase) {
                        spaced[i] = true;
                    }
                }
                case "<" -> {
                    boolean typeBefore = prev == null || prev.text.equals(".") || prev.type == T.WORD
                            && Character.isUpperCase(prev.text.charAt(0)) && !prev.text.equals(prev.text.toUpperCase());
                    if (!typeBefore && operandBefore) {
                        spaced[i] = true;
                    } else {
                        generic[i] = true;
                        genericDepth++;
                    }
                }
                case ">", ">>>" -> {
                    if (genericDepth > 0) {
                        generic[i] = true;
                        genericDepth -= k.text.length();
                    } else if (operandBefore) {
                        spaced[i] = true;
                    }
                }
                default -> {
                    if (ALWAYS_SPACED.contains(k.text)) {
                        spaced[i] = true;
                    }
                }
            }
        }

        for (int i = 0; i < toks.size(); i++) {
            Tok k = toks.get(i);
            if (i > 0) {
                Tok prev = toks.get(i - 1);
                if (init[i - 1] && prev.text.equals("{") || init[i] && k.text.equals("}")) {
                    if (k.spaceBefore && !k.text.equals("}") && !k.text.equals(",")) {
                        sb.append(' ');
                    }
                } else if (space(toks, i, prev, k, spaced, unary, generic)) {
                    sb.append(' ');
                }
            }
            sb.append(k.text);
        }
        return sb.toString();
    }

    private static boolean isOperand(Tok t) {
        if (t == null) {
            return false;
        }
        return switch (t.type) {
            case WORD -> !KEYWORDS.contains(t.text) || VALUE_WORDS.contains(t.text);
            case STRING -> true;
            case PUNCT -> t.text.equals(")") || t.text.equals("]");
            case OP -> t.text.equals("++") || t.text.equals("--");
            default -> false;
        };
    }

    /** Kommt zwischen prev und k ein Leerzeichen? */
    private static boolean space(List<Tok> toks, int i, Tok prev, Tok k, boolean[] spaced, boolean[] unary, boolean[] generic) {
        boolean keep = k.spaceBefore;
        if (k.type == T.COMMENT) {
            return true;
        }
        if (prev.type == T.OP && k.type == T.OP && !spaced[i] && !spaced[i - 1]) {
            return keep; // z. B. "- -x" nicht zu "--x" machen
        }
        if (spaced[i] || spaced[i - 1]) {
            return true;
        }
        if (generic[i]) {
            return false;
        }
        if (generic[i - 1]) {
            return k.type == T.WORD && prev.text.startsWith(">");
        }
        if (unary[i - 1]) {
            return false;
        }
        if (prev.type == T.OP && prev.text.equals("::") || k.type == T.OP && k.text.equals("::")) {
            return false;
        }
        String p = prev.text;
        String c = k.text;
        if (c.equals(":")) {
            return false;
        }
        if (c.equals(",") || c.equals(";") || c.equals(".") || p.equals(".") || p.equals("@")) {
            return false;
        }
        if (p.equals(",") || p.equals(";") || p.equals("{") && !c.equals("}") || c.equals("}") && !p.equals("{")) {
            return true;
        }
        if (p.equals("(") || p.equals("[") || c.equals(")") || c.equals("]")) {
            return false;
        }
        if (c.equals("(")) {
            if (prev.type == T.WORD) {
                return SPACE_BEFORE_PAREN.contains(p) || (KEYWORDS.contains(p) && keep);
            }
            return keep;
        }
        if (c.equals("[")) {
            return false;
        }
        if (c.equals("{")) {
            return !p.equals("]") || keep;
        }
        if (p.equals("}") && k.type == T.WORD) {
            return true;
        }
        if (p.equals(")") && (k.type == T.WORD || k.type == T.STRING)) {
            return true; // (int) x, if (a) return
        }
        if (prev.type == T.WORD && k.type == T.WORD) {
            return true;
        }
        return keep;
    }
}
