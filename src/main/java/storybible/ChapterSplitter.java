package storybible;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import storybible.reader.Block;

public final class ChapterSplitter {

    private static final String NUMBER = "(\\d+|[ivxlc]+|one|two|three|four|five|six|seven|eight|nine|ten|eleven|"
            + "twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|"
            + "(twenty|thirty|forty|fifty|sixty)([- ](one|two|three|four|five|six|seven|eight|nine))?)";
    private static final Pattern CHAPTER = Pattern.compile(
            "(?i)((chapter|part)\\s+" + NUMBER + "|prologue|epilogue|interlude)(\\s*[:.\\-–—].{0,60})?");

    /** Size of the sections made when a document has no headings at all. */
    static final int SECTION_WORDS = 2500;

    private ChapterSplitter() {}

    public static List<Chapter> split(List<Block> blocks) {
        Predicate<Block> named = b -> b.text().length() <= 80 && CHAPTER.matcher(b.text()).matches();
        // "Chapter 3" style titles win; otherwise fall back to the document's heading styles.
        Predicate<Block> isStart = blocks.stream().anyMatch(named) ? named : Block::heading;

        List<Chapter> chapters = new ArrayList<>();
        String title = "Opening";
        List<Block> current = new ArrayList<>();
        for (Block b : blocks) {
            if (isStart.test(b)) {
                // A few stray lines before the first chapter (book title, byline) are not a chapter.
                boolean frontMatter = chapters.isEmpty() && title.equals("Opening")
                        && new Chapter(title, current).words() < 100;
                if (!current.isEmpty() && !frontMatter) chapters.add(new Chapter(title, current));
                title = b.text();
                current = new ArrayList<>();
            }
            current.add(b);
        }
        if (!current.isEmpty()) chapters.add(new Chapter(title, current));

        if (chapters.size() == 1 && chapters.get(0).title().equals("Opening")) {
            List<Chapter> sections = new ArrayList<>();
            for (List<Block> part : chunks(chapters.get(0).blocks(), SECTION_WORDS)) {
                sections.add(new Chapter("Section " + (sections.size() + 1), part));
            }
            return sections;
        }
        return chapters;
    }

    /** Groups paragraphs into runs of at most maxWords (a single longer paragraph stays whole). */
    public static List<List<Block>> chunks(List<Block> blocks, int maxWords) {
        List<List<Block>> parts = new ArrayList<>();
        List<Block> part = new ArrayList<>();
        int words = 0;
        for (Block b : blocks) {
            int n = b.text().split("\\s+").length;
            if (!part.isEmpty() && words + n > maxWords) {
                parts.add(part);
                part = new ArrayList<>();
                words = 0;
            }
            part.add(b);
            words += n;
        }
        if (!part.isEmpty()) parts.add(part);
        return parts;
    }
}
