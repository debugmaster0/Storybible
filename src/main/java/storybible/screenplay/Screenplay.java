package storybible.screenplay;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/** The shapes the model fills in. The layout of the script is done by code, not by the model. */
public final class Screenplay {
    private Screenplay() {}

    public enum Kind { ACTION, DIALOGUE, TRANSITION }

    public record Element(
            Kind kind,
            @JsonPropertyDescription("Who speaks, for DIALOGUE; otherwise empty") String character,
            @JsonPropertyDescription("Short acting direction, or V.O. thoughts; usually empty") String parenthetical,
            @JsonPropertyDescription("The action, the spoken words, or the transition") String text) {}

    public record Scene(
            @JsonPropertyDescription("Like INT. TAVERN - NIGHT or EXT. FOREST ROAD - DAY") String heading,
            List<Element> elements) {}

    public record Script(List<Scene> scenes) {}

    public record Move(
            @JsonPropertyDescription("Number of the first line that happens in the new place") int line,
            @JsonPropertyDescription("Heading for the new place, like INT. OFFICE - DAY") String heading) {}

    public record Moves(List<Move> moves) {}
}
