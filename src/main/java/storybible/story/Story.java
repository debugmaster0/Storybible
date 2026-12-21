package storybible.story;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/** The shapes the model fills in. */
public final class Story {
    private Story() {}

    public enum Category { CHARACTER, LOCATION, TECHNOLOGY, ORGANIZATION, OBJECT }

    public record Fact(
            @JsonPropertyDescription("e.g. job title, rank, age, eyes, hair, build, clothing, speech habit, "
                    + "relationship, layout, how it works")
            String attribute,
            String value) {}

    public record Entity(
            Category category,
            @JsonPropertyDescription("Fullest name used in this chapter") String name,
            @JsonPropertyDescription("Other names, nicknames or titles used for it here") List<String> aliases,
            @JsonPropertyDescription("Short role, job title or function; empty if the text does not say") String role,
            @JsonPropertyDescription("Only facts stated or plainly shown in this chapter") List<Fact> facts) {}

    public record ChapterNotes(
            String summary,
            @JsonPropertyDescription("Key events in order") List<String> events,
            @JsonPropertyDescription("Point-of-view character; empty if unclear") String pointOfView,
            @JsonPropertyDescription("Where it takes place") String setting,
            @JsonPropertyDescription("When it takes place, if the text says") String time,
            @JsonPropertyDescription("Questions or threads left open") List<String> openThreads,
            List<Entity> entities) {}

    public record Group(
            Category category,
            @JsonPropertyDescription("Best name for the merged entry") String name,
            @JsonPropertyDescription("Ids of the entries that are the same thing") List<Integer> ids) {}

    public record Merges(List<Group> groups) {}

    public record Keep(@JsonPropertyDescription("Ids of the objects worth tracking") List<Integer> ids) {}

    public record Overview(
            @JsonPropertyDescription("One or two sentences") String logline,
            @JsonPropertyDescription("Full synopsis in several paragraphs, including the ending so far") String synopsis,
            List<String> themes) {}

    public record Continuity(
            @JsonPropertyDescription("Contradictions between chapters, or names that look like slips. "
                    + "Name the chapters. Empty if none.")
            List<String> inconsistencies) {}
}
