package storybible;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import storybible.ai.Llm;
import storybible.prose.ProseReport;
import storybible.reader.Block;
import storybible.timeline.Timeline;

class ExtrasTest {

    @Test
    void correctionsRespectChapters() {
        Corrections c = Corrections.parse(List.of("# fixes", "Warrior = William",
                "Chapter 1: The old man = Carter", "note: It is a dream.", "Nobody = Somebody"));
        assertEquals("William", c.rename("the warrior", "Chapter 4"));
        assertEquals("Carter", c.rename("Old man", "Chapter 1: Home"));
        assertEquals("Old man", c.rename("Old man", "Chapter 10"));
        assertTrue(c.keptApart("The old man", "Carter"));
        assertTrue(c.notesForModel().contains("It is a dream."));
        assertEquals(List.of("Nobody = Somebody"), c.unused());
    }

    @Test
    void proseReportSkipsDialogueAndFindsRepeatedOpenings() {
        String report = ProseReport.markdown("t", List.of(new Chapter("Chapter 1", List.of(new Block(
                "He saw it. He felt it. He ran. \u201CI saw saw saw nothing,\u201D she said.", false, 2)))));
        assertTrue(report.contains("\"He\" 3 times (p. 2)") || report.contains("\"He\" 3 times"), report);
        assertTrue(!report.contains("- saw:"), report);
    }

    @Test
    void timelineCountsDaysButNotFlashbacks() {
        Llm fake = new Llm() {
            @Override
            public <T> T ask(String instructions, String content, Class<T> type) {
                return type.cast(new Timeline.Moments(List.of(
                        new Timeline.Moment("", 0, "night", false, "Road", List.of("Horne"), "a"),
                        new Timeline.Moment("years ago", 900, "", true, "Farm", List.of("Horne"), "b"),
                        new Timeline.Moment("two days later", 2, "dawn", false, "Town", List.of("Horne"), "c"))));
            }
        };
        String report = new Timeline(fake, Corrections.none()).markdown("t",
                List.of(new Chapter("Chapter 1", List.of(new Block("x", false, 0)))));
        assertTrue(report.contains("| 3 | dawn | Town |"), report);
        assertTrue(report.contains("Day 1: Road (Chapter 1); Day 3: Town (Chapter 1)"), report);
    }
}
