package storybible;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MenuTest {

    @Test
    void listsStoriesButNotReports() {
        assertTrue(Menu.isStory("My Book.pages"));
        for (String report : new String[] {"a-story-bible.md", "a-story-bible-v3.md", "a-timeline.md",
                "a-prose.md", "a-corrections.txt", "a-screenplay.fountain", "README.md"}) {
            assertTrue(!Menu.isStory(report), report);
        }
    }

    @Test
    void cleansDraggedInPaths() {
        assertEquals(Path.of("/a/My Book.pages"), Menu.cleanPath("/a/My\\ Book.pages "));
        assertEquals(Path.of("/a/My Book.pages"), Menu.cleanPath("'/a/My Book.pages'"));
    }

    @Test
    void keepsTheEarlierVersionWhenSavingOverIt(@TempDir Path dir) throws Exception {
        Path out = dir.resolve("r.md");
        Jobs.save(out, "edited by hand");
        Jobs.save(out, "new");
        assertEquals("new", Files.readString(out));
        try (var kept = Files.list(dir.resolve("previous"))) {
            assertEquals("edited by hand", Files.readString(kept.findFirst().orElseThrow()));
        }
    }
}
