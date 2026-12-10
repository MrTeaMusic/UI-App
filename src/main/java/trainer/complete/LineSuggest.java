package trainer.complete;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Zeilenvorschläge wie die "Full Line Completion" in IntelliJ: schlägt den Rest der aktuellen Zeile vor
 * (grau angezeigt, Tab oder → übernimmt). Quellen: typische Muster, deine eigenen Zeilen im Code und
 * Zeilen aus den Musterlösungen der anderen Aufgaben. Zeilen, die nur in der Lösung der aktuellen
 * Aufgabe vorkommen, werden nie vorgeschlagen, damit die Lösung nicht verraten wird.
 */
public final class LineSuggest {

    /** Zeile → Aufgaben, in deren Musterlösung sie vorkommt. */
    private static volatile Map<String, Set<String>> corpus = Map.of();
    private static volatile boolean enabled = true;

    private static final Pattern RECEIVER = Pattern.compile("^([A-Za-z_]\\w*)\\.(.*)$");
    private static final Pattern NEW_VAR = Pattern.compile(
            "^(?:(?:private|public|protected|final|static)\\s+)*([A-Z][\\w.]*)(\\s*<[^=]*>)?\\s+[a-z_]\\w*\\s*=\\s*$");
    private static final Pattern THIS_ASSIGN = Pattern.compile("^this\\.(\\w+)\\s*=\\s*$");

    private LineSuggest() {
    }

    public static void setEnabled(boolean on) {
        enabled = on;
    }

    /** Musterlösungen aller Aufgaben: Aufgaben-Id → Code der Lösungsdateien. */
    public static void setSolutions(Map<String, List<String>> solutionsByTask) {
        Map<String, Set<String>> c = new HashMap<>();
        solutionsByTask.forEach((task, files) -> {
            for (String f : files) {
                for (String line : f.split("\n")) {
                    String n = normalize(line);
                    if (useful(n)) {
                        c.computeIfAbsent(n, k -> new HashSet<>()).add(task);
                    }
                }
            }
        });
        corpus = c;
    }

    /**
     * Rest der Zeile als Vorschlag, oder null.
     *
     * @param task Id der offenen Aufgabe (deren eigene Lösung bleibt geheim), null für die Spielwiese
     */
    public static String suggest(String text, int caret, String task) {
        if (!enabled || caret > text.length()) {
            return null;
        }
        int ls = text.lastIndexOf('\n', caret - 1) + 1;
        int le = text.indexOf('\n', caret);
        if (le < 0) {
            le = text.length();
        }
        if (!text.substring(caret, le).isBlank()) {
            return null; // nur am Zeilenende
        }
        String typed = text.substring(ls, caret).stripLeading();
        if (typed.length() < 3 || !typed.equals(normalize(typed) + (typed.endsWith(" ") ? " " : ""))
                || typed.startsWith("//") || typed.startsWith("*") || typed.startsWith("/*")) {
            return null;
        }

        // feste Muster
        Matcher m = NEW_VAR.matcher(typed);
        if (m.matches() && !m.group(1).equals("String")) {
            return "new " + m.group(1) + (m.group(2) != null ? "<>" : "") + "();";
        }
        m = THIS_ASSIGN.matcher(typed);
        if (m.matches()) {
            return m.group(1) + ";";
        }

        String best = null;
        int bestScore = 0;
        // eigene Zeilen zählen mehr
        Map<String, Integer> pool = new HashMap<>();
        for (String line : text.substring(0, ls).split("\n")) {
            String n = normalize(line);
            if (useful(n)) {
                pool.merge(n, 3, Integer::sum);
            }
        }
        if (le < text.length()) {
            for (String line : text.substring(le + 1).split("\n")) {
                String n = normalize(line);
                if (useful(n)) {
                    pool.merge(n, 3, Integer::sum);
                }
            }
        }
        for (Map.Entry<String, Set<String>> e : corpus.entrySet()) {
            Set<String> tasks = e.getValue();
            if (task != null && tasks.contains(task) && tasks.size() < 3) {
                continue; // steht (fast) nur in der Lösung dieser Aufgabe
            }
            pool.merge(e.getKey(), tasks.size(), Integer::sum);
        }

        Matcher tr = RECEIVER.matcher(typed);
        for (Map.Entry<String, Integer> e : pool.entrySet()) {
            String line = e.getKey();
            String rest = null;
            int score = e.getValue();
            if (line.length() > typed.length() && line.startsWith(typed)) {
                rest = line.substring(typed.length());
                score += 10;
            } else if (tr.matches() && tr.group(2).length() >= 2) {
                // gleicher Aufruf an einem anderen Objekt: btnStop.setEn → setEnabled(false);
                Matcher lr = RECEIVER.matcher(line);
                if (lr.matches() && !lr.group(1).equals(tr.group(1)) && lr.group(2).length() > tr.group(2).length()
                        && lr.group(2).startsWith(tr.group(2))) {
                    rest = lr.group(2).substring(tr.group(2).length());
                }
            }
            if (rest == null || rest.isBlank() || !namesKnown(rest, text)) {
                continue;
            }
            // kürzere Ergänzungen bei gleicher Wertung bevorzugen (weniger geraten)
            if (score > bestScore || score == bestScore && best != null && rest.length() < best.length()) {
                best = rest;
                bestScore = score;
            }
        }
        return best;
    }

    private static final Pattern VAR_USE = Pattern.compile("(?<![.\\w])([a-z_]\\w*)(?=\\s*[.,);\\]\\[+\\-*/<>=])");
    private static final Set<String> FREE = Set.of("true", "false", "null", "this", "super", "new", "return", "int",
            "double", "boolean", "char", "long", "float", "i", "j", "e", "evt", "args");

    /** Variablen, die der Vorschlag benutzt, müssen im Code schon vorkommen (sonst wäre es nur geraten). */
    private static boolean namesKnown(String rest, String text) {
        Matcher m = VAR_USE.matcher(rest);
        while (m.find()) {
            String name = m.group(1);
            if (FREE.contains(name) || rest.substring(0, m.start()).matches("(?s).*[\\w>\\]]\\s+$")) {
                continue;
            }
            if (!Pattern.compile("\\b" + Pattern.quote(name) + "\\b").matcher(text).find()) {
                return false;
            }
        }
        return true;
    }

    private static String normalize(String line) {
        return line.strip().replaceAll("[ \\t]+", " ");
    }

    private static boolean useful(String n) {
        return n.length() > 4 && !n.startsWith("//") && !n.startsWith("*") && !n.startsWith("/*")
                && !n.startsWith("import ") && !n.startsWith("package ") && n.chars().anyMatch(Character::isLetter);
    }
}
