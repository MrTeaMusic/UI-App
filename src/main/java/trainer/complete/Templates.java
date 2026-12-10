package trainer.complete;

import trainer.complete.Completion.Item;
import trainer.complete.Completion.Kind;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Vorlagen wie in IntelliJ: Live-Templates ("sout", "psvm", "fori" … und dann Tab)
 * und Postfix-Vervollständigung ("name.sout", "liste.for", "x.var" …).
 */
final class Templates {

    private static final char C = Completion.CARET;
    private static final int POSTFIX_RANK = 10;

    private static final Pattern DECL = Pattern.compile(
            "\\b([A-Z][\\w$]*(?:\\s*<[^;(){}]*?>)?(?:\\s*\\[\\s*\\])?|int|double|boolean|char|long|float)\\s+([a-z_][\\w$]*)\\s*(?:=|;|,|\\)|:)");
    private static final Pattern CLASS_NAME = Pattern.compile("[A-Z]\\w*(\\.[A-Z]\\w*)*");

    private Templates() {
    }

    /* ------------------------------------------------------------ Live-Templates */

    /** Alle Live-Templates für die Stelle caret (einige setzen die nächste Variable oder die Methode ein). */
    static List<Item> live(String text, int caret) {
        String[] var = lastVariable(text, caret, false);
        String[] arr = lastVariable(text, caret, true);
        String[] method = enclosingMethod(text, caret);
        List<Item> l = new ArrayList<>();
        add(l, "sout", "System.out.println(…)", "System.out.println(" + C + ");");
        add(l, "soutv", "Variable ausgeben", var == null
                ? "System.out.println(\"" + C + " = \" + );"
                : "System.out.println(\"" + var[1] + " = \" + " + var[1] + ");");
        add(l, "soutm", "Methodenname ausgeben", "System.out.println(\"" + (method == null ? C : method[0]) + "\");");
        add(l, "soutp", "Parameter ausgeben", "System.out.println(" + (method == null ? String.valueOf(C) : paramsOut(method[1])) + ");");
        add(l, "souf", "System.out.printf(…)", "System.out.printf(\"" + C + "\");");
        add(l, "serr", "System.err.println(…)", "System.err.println(" + C + ");");
        String main = "public static void main(String[] args) {\n    " + C + "\n}";
        add(l, "psvm", "main-Methode", main);
        add(l, "main", "main-Methode", main);
        add(l, "fori", "for (int i = 0; i < …; i++)", "for (int i = 0; i < " + C + "; i++) {\n    \n}");
        add(l, "iter", "for (… : …)", "for (var item : " + C + ") {\n    \n}");
        add(l, "itar", "Array durchlaufen", arr == null
                ? "for (int i = 0; i < " + C + ".length; i++) {\n    \n}"
                : "for (int i = 0; i < " + arr[1] + ".length; i++) {\n    " + arr[0].replaceAll("\\s*\\[\\s*]$", "")
                + " " + elementName(arr[1]) + " = " + arr[1] + "[i];\n    " + C + "\n}");
        add(l, "ifn", "if (… == null)", var == null
                ? "if (" + C + " == null) {\n    \n}"
                : "if (" + var[1] + " == null) {\n    " + C + "\n}");
        add(l, "inn", "if (… != null)", var == null
                ? "if (" + C + " != null) {\n    \n}"
                : "if (" + var[1] + " != null) {\n    " + C + "\n}");
        add(l, "psf", "public static final", "public static final ");
        add(l, "psfs", "public static final String", "public static final String ");
        add(l, "psfi", "public static final int", "public static final int ");
        add(l, "prsf", "private static final", "private static final ");
        add(l, "St", "String", "String ");
        add(l, "thr", "throw new …", "throw new " + C);
        add(l, "lambda", "() -> …", "() -> " + C);
        return l;
    }

    /** Live-Template, dessen Kürzel genau vor dem Cursor steht (für Tab), sonst null. */
    static Item expand(String text, int caret) {
        Matcher m = Pattern.compile("(?:^|[\\s;{}(])([A-Za-z]+)$").matcher(text.substring(0, caret));
        if (!m.find()) {
            return null;
        }
        String key = m.group(1);
        for (Item it : live(text, caret)) {
            if (it.label().equals(key)) {
                return new Item(it.label(), it.detail(), it.insert(), it.kind(), it.rank(), caret - key.length());
            }
        }
        return null;
    }

    private static void add(List<Item> l, String key, String detail, String insert) {
        l.add(new Item(key, detail, insert, Kind.SNIPPET, 0));
    }

    /** Letzte Variable vor dem Cursor: {Typ, Name}; arrays = nur Arrays. */
    private static String[] lastVariable(String text, int caret, boolean arrays) {
        String before = text.substring(0, caret);
        Matcher m = DECL.matcher(before);
        String[] found = null;
        while (m.find()) {
            if (arrays != m.group(1).endsWith("]")) {
                continue;
            }
            found = new String[]{m.group(1), m.group(2)};
        }
        return found;
    }

    /** {Klasse.methode, Parameterliste} der Methode, in der der Cursor steht. */
    private static String[] enclosingMethod(String text, int caret) {
        Matcher m = Completion.METHOD_DECL.matcher(text.substring(0, caret));
        String[] found = null;
        while (m.find()) {
            String type = m.group(2).trim();
            if (Completion.NOT_TYPES.contains(type) || Completion.NOT_TYPES.contains(m.group(3))) {
                continue;
            }
            String cls = Completion.enclosingClass(text, m.start());
            found = new String[]{(cls == null ? "" : cls + ".") + m.group(3), m.group(4)};
        }
        return found;
    }

    private static String paramsOut(String params) {
        StringBuilder sb = new StringBuilder();
        for (String p : params.split(",")) {
            String[] w = p.trim().split("\\s+");
            String name = w[w.length - 1];
            if (name.isEmpty()) {
                continue;
            }
            sb.append(sb.length() == 0 ? "\"" : " + \", ").append(name).append(" = \" + ").append(name);
        }
        return sb.toString();
    }

    private static String elementName(String arrayName) {
        if (arrayName.endsWith("s") && arrayName.length() > 1) {
            return arrayName.substring(0, arrayName.length() - 1);
        }
        return arrayName + "Item";
    }

    /* ------------------------------------------------------------ Postfix */

    /**
     * Postfix-Vorlagen für "ausdruck.": ersetzen den Ausdruck samt Punkt.
     *
     * @param typeOf liefert für einen Ausdruck {Typ oder "var", "array"/"list"/"string"/"", Elementtyp}, oder null
     */
    static List<Item> postfix(String before, int dot, String q, String text, int caret, Function<String, String[]> typeOf) {
        int start;
        String expr;
        String[] t;
        if (q.isEmpty() && dot > 0 && before.charAt(dot - 1) == '"') {
            int i = dot - 2;
            while (i >= 0 && !(before.charAt(i) == '"' && (i == 0 || before.charAt(i - 1) != '\\'))) {
                i--;
            }
            if (i < 0) {
                return List.of();
            }
            start = i;
            expr = before.substring(i, dot);
            t = new String[]{"String", "string", "var"};
        } else {
            if (q.isEmpty() || Character.isDigit(q.charAt(0)) || q.equals("this") || q.equals("super")) {
                return List.of();
            }
            start = before.lastIndexOf(q, dot);
            if (start < 0) {
                return List.of();
            }
            expr = q;
            Matcher nm = Pattern.compile("\\bnew\\s+$").matcher(before.substring(0, start));
            if (nm.find()) {
                String cls = q.contains("(") ? q.substring(0, q.indexOf('(')) : q;
                if (cls.isEmpty()) {
                    return List.of();
                }
                start = nm.start();
                expr = "new " + q;
                t = new String[]{cls, "", "var"};
            } else {
                t = typeOf.apply(q);
                if (t == null && CLASS_NAME.matcher(q).matches()) {
                    return List.of(); // Klassenname wie JOptionPane: hier passen nur statische Mitglieder
                }
            }
        }
        String type = t == null ? "var" : t[0];
        String kind = t == null ? "" : t[1];
        String elem = t == null ? "var" : t[2];
        String name = nameFor(type, expr);

        List<Item> l = new ArrayList<>();
        post(l, start, "sout", "System.out.println(…)", "System.out.println(" + expr + ");");
        post(l, start, "var", type + " " + name + " = …", type + " " + name + " = " + expr + ";");
        post(l, start, "if", "if (…)", "if (" + expr + ") {\n    " + C + "\n}");
        post(l, start, "not", "!…", "!" + expr);
        post(l, start, "null", "if (… == null)", "if (" + expr + " == null) {\n    " + C + "\n}");
        post(l, start, "nn", "if (… != null)", "if (" + expr + " != null) {\n    " + C + "\n}");
        post(l, start, "for", "for (… : …)", "for (" + elem + " item : " + expr + ") {\n    " + C + "\n}");
        String bound = switch (kind) {
            case "array" -> expr + ".length";
            case "list" -> expr + ".size()";
            case "string" -> expr + ".length()";
            default -> expr;
        };
        post(l, start, "fori", "for (int i = 0; …; i++)", "for (int i = 0; i < " + bound + "; i++) {\n    " + C + "\n}");
        post(l, start, "return", "return …;", "return " + expr + ";");
        post(l, start, "par", "(…)", "(" + expr + ")");
        post(l, start, "cast", "((Typ) …)", "((" + C + ") " + expr + ")");
        post(l, start, "arg", "methode(…)", C + "(" + expr + ")");
        post(l, start, "try", "try { … } catch", "try {\n    " + expr + ";\n} catch (Exception e) {\n    " + C + "\n}");
        return l;
    }

    private static void post(List<Item> l, int from, String key, String detail, String insert) {
        l.add(new Item(key, detail, insert, Kind.SNIPPET, POSTFIX_RANK, from));
    }

    /** Variablenname wie in IntelliJ: getText() → text, JButton → button, String → s. */
    private static String nameFor(String type, String expr) {
        Matcher get = Pattern.compile("(?:get|is)([A-Z]\\w*)\\(\\)$").matcher(expr);
        if (get.find()) {
            return decap(get.group(1));
        }
        String base = type.replaceAll("<.*>", "").replace("[]", "");
        base = base.substring(base.lastIndexOf('.') + 1);
        if (base.equals("var") || base.isEmpty() || Character.isLowerCase(base.charAt(0))) {
            return "value";
        }
        if (base.equals("String")) {
            return "s";
        }
        if (base.length() > 1 && base.charAt(0) == 'J' && Character.isUpperCase(base.charAt(1))) {
            base = base.substring(1);
        }
        String n = decap(base);
        return type.endsWith("[]") ? n + "s" : n;
    }

    private static String decap(String s) {
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }
}
