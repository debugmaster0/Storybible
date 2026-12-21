package storybible;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The author's fixes, applied on top of what the model said. One per line:
 * <pre>
 *   Warrior = William Berneth              the same person or thing everywhere
 *   Chapter 9: The old man = Pub stranger  only in that chapter (also separates two same-named people)
 *   note: The beach in chapter 2 is a dream.
 *   # a comment
 * </pre>
 */
public final class Corrections {

    private record Rule(String chapter, String from, String to, String line) {}

    private static final Pattern SCOPE = Pattern.compile("(?i)((chapter|part)\\s+[^:=]+|prologue|epilogue|interlude)\\s*:(.*)");

    private final List<Rule> rules = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();
    private final Set<Rule> used = new LinkedHashSet<>();

    public static Corrections none() {
        return new Corrections();
    }

    public static Corrections read(Path file) throws IOException {
        return parse(Files.readAllLines(file));
    }

    public static Corrections parse(List<String> lines) {
        Corrections c = new Corrections();
        for (String raw : lines) {
            String line = raw.replace("\uFEFF", "").strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.toLowerCase(Locale.ROOT).startsWith("note:")) {
                c.notes.add(line.substring(5).strip());
                continue;
            }
            String chapter = "";
            String rest = line;
            Matcher scope = SCOPE.matcher(line);
            if (scope.matches()) {
                chapter = scope.group(1).strip();
                rest = scope.group(3);
            }
            String[] sides = rest.split("=", -1);
            if (sides.length != 2 || sides[0].isBlank() || sides[1].isBlank()) {
                throw new IllegalArgumentException("Cannot read this correction (expected \"Old name = New name\" "
                        + "or \"note: ...\"): " + line);
            }
            c.rules.add(new Rule(chapter, sides[0].strip(), sides[1].strip(), line));
        }
        return c;
    }

    /** The corrected name for something found in the given chapter. */
    public String rename(String name, String chapterTitle) {
        // Chapter-only rules are more specific, so they are tried first.
        for (boolean scoped : new boolean[] {true, false}) {
            for (Rule r : rules) {
                if (r.chapter().isEmpty() == scoped || !key(r.from()).equals(key(name))) continue;
                if (scoped && !sameChapter(r.chapter(), chapterTitle)) continue;
                used.add(r);
                return r.to();
            }
        }
        return name;
    }

    /** True if a chapter rule says these two names are different people, so they must not be merged. */
    public boolean keptApart(String a, String b) {
        return rules.stream().filter(r -> !r.chapter().isEmpty()).anyMatch(r ->
                (key(r.from()).equals(key(a)) && key(r.to()).equals(key(b)))
                        || (key(r.from()).equals(key(b)) && key(r.to()).equals(key(a))));
    }

    /** Text to add to a question for the model; empty when there are no notes. */
    public String notesForModel() {
        return notes.isEmpty() ? "" : "\n\nTHE AUTHOR'S NOTES (these are correct)\n- " + String.join("\n- ", notes) + "\n";
    }

    /** Rules that never matched anything, so the author can check the spelling. */
    public List<String> unused() {
        return rules.stream().filter(r -> !used.contains(r)).map(Rule::line).toList();
    }

    private static boolean sameChapter(String wanted, String title) {
        String w = wanted.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        String t = title.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        // "Chapter 1" must match "Chapter 1: Home" but not "Chapter 10".
        return t.equals(w) || (t.startsWith(w) && !Character.isLetterOrDigit(t.charAt(w.length())));
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT).strip().replaceFirst("^the\\s+", "");
    }
}
