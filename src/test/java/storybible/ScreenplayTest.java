package storybible;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import storybible.ai.Llm;
import storybible.reader.Block;
import storybible.screenplay.Screenplay;
import storybible.screenplay.ScreenplayConverter;

class ScreenplayTest {

    @Test
    void writesFountainAndListsDroppedDialogue() {
        Llm fake = new Llm() {
            @Override
            public <T> T ask(String instructions, String content, Class<T> type) {
                return type.cast(new Screenplay.Script(List.of(new Screenplay.Scene("Int. Pub - Night", List.of(
                        new Screenplay.Element(Screenplay.Kind.ACTION, "", "", "Horne sits."),
                        new Screenplay.Element(Screenplay.Kind.DIALOGUE, "Horne", "(quietly)",
                                "\u201CI\u2019m not going back.\u201D"))))));
            }
        };
        var converter = new ScreenplayConverter(fake);
        String script = converter.convert("t", List.of(new Chapter("Chapter 1", List.of(
                new Block("Chapter 1", false, 0),
                new Block("\u201CI'm not going back,\u201D he said. \u201CYou cannot make me.\u201D", false, 0)))));

        assertTrue(script.contains("INT. PUB - NIGHT\n\nHorne sits.\n\nHORNE\n(quietly)\nI\u2019m not going back.\n"), script);
        assertTrue(script.contains("- You cannot make me."), script);
        assertTrue(!script.contains("- I'm not going back"), script);
        assertTrue(converter.summary().startsWith("kept 1 of 2"), converter.summary());
    }
}
