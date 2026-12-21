package storybible;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import storybible.ai.CachingLlm;
import storybible.ai.Llm;
import storybible.reader.Block;
import storybible.story.ReportWriter;
import storybible.story.Story;
import storybible.story.StoryAnalyzer;

class PipelineTest {

    private static Block p(String text) {
        return new Block(text, false, 0);
    }

    @Test
    void findsChaptersAndIgnoresLookalikeSentences() {
        List<Chapter> chapters = ChapterSplitter.split(List.of(
                p("My Book"), p("Prologue"), p("It began."), p("Chapter Twenty-One: Home"),
                p("Part one of the plan was simple.")));
        assertEquals(List.of("Prologue", "Chapter Twenty-One: Home"),
                chapters.stream().map(Chapter::title).toList());
    }

    @Test
    void splitsLongTextWithoutHeadings() {
        List<Block> blocks = java.util.Collections.nCopies(100, p("word ".repeat(100).strip()));
        List<Chapter> chapters = ChapterSplitter.split(blocks);
        assertEquals(10_000, chapters.stream().mapToInt(Chapter::words).sum());
        assertEquals("Section 1", chapters.get(0).title());
        assertTrue(chapters.stream().allMatch(c -> c.words() <= ChapterSplitter.SECTION_WORDS));
    }

    @Test
    void listsBackgroundObjectsBrieflyAndCombinesDuplicates() throws Exception {
        Llm fake = new Llm() {
            @Override
            public <T> T ask(String instructions, String content, Class<T> type) {
                Object answer;
                if (type == Story.ChapterNotes.class) {
                    answer = new Story.ChapterNotes("s", List.of(), "", "", "", List.of(), List.of(
                            entity(Story.Category.CHARACTER, "The Baker"),
                            entity(Story.Category.OBJECT, "Onion"),
                            entity(Story.Category.OBJECT, "Sword"),
                            entity(Story.Category.TECHNOLOGY, "The Sword")));
                } else if (type == Story.Merges.class) {
                    answer = new Story.Merges(List.of());
                } else if (type == Story.Keep.class) {
                    answer = new Story.Keep(List.of());
                } else if (type == Story.Overview.class) {
                    answer = new Story.Overview("log", "syn", List.of());
                } else {
                    answer = new Story.Continuity(List.of());
                }
                return type.cast(answer);
            }
        };
        String report = ReportWriter.markdown("t", new StoryAnalyzer(fake)
                .analyze(ChapterSplitter.split(List.of(p("Chapter 1"), p("Text.")))));
        assertTrue(report.contains("**Also mentioned:** Onion (Ch. 1)"), report);
        assertTrue(!report.contains("### Onion"), report);
        assertEquals(1, report.split("### (The )?Sword", -1).length - 1, report);
    }

    private static Story.Entity entity(Story.Category category, String name) {
        return new Story.Entity(category, name, List.of("-"), ",", List.of());
    }

    @Test
    void mergesNamesKeepsChapterNumbersAndCaches(@TempDir Path dir) throws Exception {
        int[] calls = {0};
        Llm fake = new Llm() {
            @Override
            public <T> T ask(String instructions, String content, Class<T> type) {
                calls[0]++;
                Object answer;
                if (type == Story.ChapterNotes.class) {
                    boolean one = content.startsWith("Chapter 1");
                    var mara = new Story.Entity(Story.Category.CHARACTER, one ? "Mara Okafor" : "Okafor",
                            List.of(), one ? "chief engineer" : "",
                            List.of(new Story.Fact("eyes", one ? "green" : "brown")));
                    answer = new Story.ChapterNotes("s", List.of("e"), "Mara", "station", "", List.of(), List.of(mara));
                } else if (type == Story.Merges.class) {
                    answer = new Story.Merges(List.of(
                            new Story.Group(Story.Category.CHARACTER, "Mara Okafor", List.of(0, 1, 99))));
                } else if (type == Story.Overview.class) {
                    answer = new Story.Overview("log", "syn", List.of("t"));
                } else {
                    answer = new Story.Continuity(List.of("eye colour changes"));
                }
                return type.cast(answer);
            }
        };
        List<Chapter> chapters = ChapterSplitter.split(List.of(
                new Block("Chapter 1", false, 1), new Block("Mara Okafor waits.", false, 1),
                new Block("Chapter 2", false, 2), new Block("Okafor leaves.", false, 3)));
        Llm cached = new CachingLlm(fake, dir, "m");

        String report = ReportWriter.markdown("t", new StoryAnalyzer(cached).analyze(chapters));
        assertTrue(report.contains("**Appears in:** Ch. 1, Ch. 2"), report);
        assertTrue(report.contains("**Named on pages:** 1, 3"), report);
        assertTrue(report.contains("green (Ch. 1); brown (Ch. 2)"), report);
        assertTrue(report.contains("**Also called:** Okafor"), report);

        int first = calls[0];
        new StoryAnalyzer(cached).analyze(chapters);
        assertEquals(first, calls[0]);
        assertTrue(Files.list(dir).count() > 0);
    }
}
