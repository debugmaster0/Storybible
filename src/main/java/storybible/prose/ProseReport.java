package storybible.prose;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import storybible.Chapter;
import storybible.reader.Block;

/** Habits worth a second look, counted by plain code: no AI, so it is fast and repeatable. */
public final class ProseReport {
    private ProseReport() {}

    static final int LONG_SENTENCE = 35;

    private static final List<String> FILTER_WORDS = List.of("saw", "felt", "heard", "noticed", "watched", "looked",
            "seemed", "realized", "wondered", "thought", "knew", "began", "started", "suddenly", "just", "very");
    private static final Set<String> COMMON = new HashSet<>(List.of(("the and a an of to in on at for with from by as is was were be "
            + "been being are am he she it they them his her its their him you your i me my we our us that this these "
            + "those there here then than so but or nor if not no yes do did does done have has had having would could "
            + "should will can may might must shall into onto over under out up down off back about after before again "
            + "against between through during while when where who whom which what how why all any both each few more "
            + "most other some such only own same too very just also one two three still even now way like before "
            + "around toward towards himself herself itself themselves didn't don't wasn't couldn't he'd i'm i've "
            + "it's that's he's she's you're i'll we're they're wouldn't can't won't isn't").split(" ")));
    private static final Pattern QUOTED = Pattern.compile("[\"\u201C][^\"\u201C\u201D]*[\"\u201D]?");
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?][\"\u201D\u2019]?)\\s+");
    private static final Pattern WORD = Pattern.compile("[\\p{L}]+(?:['\u2019][\\p{L}]+)*");

    public static String markdown(String title, List<Chapter> chapters) {
        StringBuilder details = new StringBuilder();
        StringBuilder table = new StringBuilder("| Chapter | Words | Words per sentence | Long sentences | "
                + "Filter words per 1,000 |\n|---|---|---|---|---|\n");
        Map<String, Integer> words = new HashMap<>();
        Map<String, Integer> capitalised = new HashMap<>();
        Map<String, Integer> phrases = new HashMap<>();
        Map<String, Integer> filters = new HashMap<>();

        for (Chapter chapter : chapters) {
            List<String> longOnes = new ArrayList<>();
            List<String> repeats = new ArrayList<>();
            int sentences = 0;
            int chapterWords = 0;
            int narrationWords = 0;
            int filterHits = 0;
            List<String> run = new ArrayList<>();
            String runWord = "";
            for (Block block : chapter.blocks()) {
                if (block.text().equals(chapter.title())) continue;
                String where = block.page() > 0 ? " (p. " + block.page() + ")" : "";
                for (String sentence : SENTENCE_END.split(block.text())) {
                    List<String> found = wordsIn(sentence);
                    if (found.isEmpty()) continue;
                    sentences++;
                    chapterWords += found.size();
                    if (found.size() > LONG_SENTENCE) longOnes.add(found.size() + " words" + where + ": " + shorten(sentence));
                    String previous = "";
                    String beforeThat = "";
                    for (String w : found) {
                        String lower = w.toLowerCase(Locale.ROOT);
                        words.merge(lower, 1, Integer::sum);
                        if (Character.isUpperCase(w.charAt(0))) capitalised.merge(lower, 1, Integer::sum);
                        if (!beforeThat.isEmpty() && !(COMMON.contains(beforeThat) && COMMON.contains(previous)
                                && COMMON.contains(lower))) {
                            phrases.merge(beforeThat + " " + previous + " " + lower, 1, Integer::sum);
                        }
                        beforeThat = previous;
                        previous = lower;
                    }
                }
                // Dialogue is how characters talk, so the narration habits below skip it.
                String narration = QUOTED.matcher(block.text()).replaceAll(" ");
                for (String sentence : SENTENCE_END.split(narration)) {
                    List<String> found = wordsIn(sentence);
                    if (found.isEmpty()) continue;
                    narrationWords += found.size();
                    for (String w : found) {
                        String lower = w.toLowerCase(Locale.ROOT);
                        if (FILTER_WORDS.contains(lower)) {
                            filters.merge(lower, 1, Integer::sum);
                            filterHits++;
                        }
                    }
                    String first = found.get(0);
                    if (first.equals(runWord)) {
                        run.add(sentence.strip());
                    } else {
                        endRun(repeats, runWord, run, where);
                        runWord = first;
                        run.clear();
                        run.add(sentence.strip());
                    }
                }
            }
            endRun(repeats, runWord, run, "");
            table.append(String.format(Locale.US, "| %s | %,d | %.0f | %d | %.0f |%n", chapter.title(), chapterWords,
                    sentences == 0 ? 0.0 : (double) chapterWords / sentences, longOnes.size(),
                    narrationWords == 0 ? 0.0 : filterHits * 1000.0 / narrationWords));
            if (longOnes.isEmpty() && repeats.isEmpty()) continue;
            details.append("## ").append(chapter.title()).append("\n\n");
            list(details, "**Sentences in a row starting with the same word**", repeats);
            list(details, "**Sentences over " + LONG_SENTENCE + " words**", longOnes);
        }

        StringBuilder out = new StringBuilder("# Prose report: ").append(title).append("\n\n")
                .append("Counts to help you look, not rules. A repeat can be deliberate.\n\n")
                .append(table).append('\n');
        list(out, "## Filter and filler words in narration", top(filters, 20, 2));
        // Mostly-capitalised words are names, which are meant to repeat.
        Map<String, Integer> plain = new LinkedHashMap<>();
        words.forEach((w, n) -> {
            if (!COMMON.contains(w) && w.length() > 2 && capitalised.getOrDefault(w, 0) * 2 < n) plain.put(w, n);
        });
        list(out, "## Most used words (names and common words left out)", top(plain, 30, 5));
        list(out, "## Repeated three-word phrases", top(phrases, 30, 4));
        return out.append(details).toString();
    }

    private static List<String> wordsIn(String text) {
        List<String> found = new ArrayList<>();
        Matcher m = WORD.matcher(text);
        while (m.find()) found.add(m.group().replace('\u2019', '\''));
        return found;
    }

    private static void endRun(List<String> repeats, String word, List<String> run, String where) {
        if (run.size() >= 3) {
            repeats.add("\"" + word + "\" " + run.size() + " times" + where + ": " + shorten(String.join(" ", run)));
        }
    }

    private static List<String> top(Map<String, Integer> counts, int limit, int atLeast) {
        return counts.entrySet().stream()
                .filter(e -> e.getValue() >= atLeast)
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(limit)
                .map(e -> e.getKey() + ": " + e.getValue())
                .toList();
    }

    private static String shorten(String s) {
        String t = s.strip();
        return t.length() <= 160 ? t : t.substring(0, t.lastIndexOf(' ', 160) > 0 ? t.lastIndexOf(' ', 160) : 160) + "...";
    }

    private static void list(StringBuilder out, String heading, List<String> items) {
        if (items.isEmpty()) return;
        out.append(heading).append("\n\n");
        items.forEach(i -> out.append("- ").append(i).append('\n'));
        out.append('\n');
    }
}
