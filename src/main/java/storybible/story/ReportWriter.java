package storybible.story;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import storybible.Chapter;

public final class ReportWriter {
    private ReportWriter() {}

    public static String markdown(String title, StoryAnalyzer.Bible bible) {
        StringBuilder out = new StringBuilder();
        Story.Overview o = bible.overview();
        int words = bible.chapters().stream().mapToInt(Chapter::words).sum();
        out.append("# Story Bible: ").append(title).append("\n\n")
                .append(String.format(Locale.US, "%,d words, %d chapters/sections%n%n", words, bible.chapters().size()));
        out.append("## Logline\n\n").append(o.logline()).append("\n\n");
        out.append("## Synopsis\n\n").append(o.synopsis()).append("\n\n");
        bullets(out, "## Themes", o.themes());
        bullets(out, "## Continuity check", bible.inconsistencies());

        Map<Story.Category, String> headings = new LinkedHashMap<>();
        headings.put(Story.Category.CHARACTER, "Characters");
        headings.put(Story.Category.LOCATION, "Locations");
        headings.put(Story.Category.TECHNOLOGY, "Technology");
        headings.put(Story.Category.ORGANIZATION, "Organizations");
        headings.put(Story.Category.OBJECT, "Objects");
        headings.forEach((category, heading) -> {
            List<StoryAnalyzer.Profile> group = bible.profiles().stream()
                    .filter(p -> p.category() == category).toList();
            List<StoryAnalyzer.Profile> minor = bible.minor().stream()
                    .filter(p -> p.category() == category).toList();
            if (group.isEmpty() && minor.isEmpty()) return;
            out.append("## ").append(heading).append("\n\n");
            if (!group.isEmpty()) out.append("| Name | Role | Chapters |\n|---|---|---|\n");
            for (StoryAnalyzer.Profile p : group) {
                out.append("| ").append(cell(p.name())).append(" | ").append(cell(String.join("; ", p.roles())))
                        .append(" | ").append(cell(chapterNames(bible, p))).append(" |\n");
            }
            out.append('\n');
            group.forEach(p -> profile(out, bible, p));
            if (!minor.isEmpty()) {
                out.append("**Also mentioned:** ").append(String.join(", ", minor.stream()
                        .map(p -> p.name() + " (" + chapterNames(bible, p) + ")").toList())).append("\n\n");
            }
        });

        out.append("## Chapter details\n\n");
        for (int i = 0; i < bible.chapters().size(); i++) {
            Chapter c = bible.chapters().get(i);
            Story.ChapterNotes n = bible.notes().get(i);
            out.append("### ").append(c.title()).append("\n\n");
            List<String> meta = new ArrayList<>();
            meta.add(String.format(Locale.US, "%,d words", c.words()));
            if (!c.pages().isEmpty()) meta.add(c.pages());
            if (!n.pointOfView().isBlank()) meta.add("POV: " + n.pointOfView());
            if (!n.setting().isBlank()) meta.add("Setting: " + n.setting());
            if (!n.time().isBlank()) meta.add("Time: " + n.time());
            out.append('*').append(String.join(" · ", meta)).append("*\n\n").append(n.summary()).append("\n\n");
            bullets(out, "**Events**", n.events());
            bullets(out, "**Open threads**", n.openThreads());
        }
        return out.toString();
    }

    /** Short names taken from the story's own headings, so "Chapter 1" stays 1 even after a prologue. */
    static String label(StoryAnalyzer.Bible bible, int number) {
        String title = bible.chapters().get(number - 1).title();
        String head = title.split("\\s*[:–—]|\\.\\s| - ", 2)[0];
        return head.length() <= 30 ? head.replaceFirst("(?i)^chapter\\s+", "Ch. ") : "Ch. #" + number;
    }

    private static String chapterNames(StoryAnalyzer.Bible bible, StoryAnalyzer.Profile p) {
        return String.join(", ", p.chapters().stream().map(n -> label(bible, n)).toList());
    }

    private static void profile(StringBuilder out, StoryAnalyzer.Bible bible, StoryAnalyzer.Profile p) {
        out.append("### ").append(p.name()).append("\n\n");
        if (!p.aliases().isEmpty()) out.append("- **Also called:** ").append(String.join(", ", p.aliases())).append('\n');
        if (!p.roles().isEmpty()) out.append("- **Role:** ").append(String.join("; ", p.roles())).append('\n');
        out.append("- **Appears in:** ").append(chapterNames(bible, p)).append('\n');
        if (!p.pages().isEmpty()) out.append("- **Named on pages:** ").append(join(p.pages())).append('\n');
        Map<String, List<String>> byAttribute = new LinkedHashMap<>();
        for (StoryAnalyzer.Sourced f : p.facts()) {
            byAttribute.computeIfAbsent(f.attribute().toLowerCase(Locale.ROOT), k -> new ArrayList<>())
                    .add(f.value() + " (" + label(bible, f.chapter()) + ")");
        }
        byAttribute.forEach((attribute, values) -> out.append("- **")
                .append(Character.toUpperCase(attribute.charAt(0))).append(attribute.substring(1))
                .append(":** ").append(String.join("; ", values)).append('\n'));
        out.append('\n');
    }

    private static void bullets(StringBuilder out, String heading, List<String> items) {
        if (items.isEmpty()) return;
        out.append(heading).append("\n\n");
        items.forEach(i -> out.append("- ").append(i).append('\n'));
        out.append('\n');
    }

    private static String join(java.util.Set<Integer> numbers) {
        return String.join(", ", numbers.stream().map(String::valueOf).toList());
    }

    private static String cell(String s) {
        return s.replace("|", "\\|").replace('\n', ' ');
    }
}
