package storybible;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import storybible.ai.CachingLlm;
import storybible.ai.Llm;
import storybible.ai.OllamaLlm;
import storybible.prose.ProseReport;
import storybible.reader.DocumentReader;
import storybible.screenplay.ScreenplayConverter;
import storybible.story.ReportWriter;
import storybible.story.StoryAnalyzer;
import storybible.timeline.Timeline;

/** Everything that can be done with one story file. Used by both the menu and the command line. */
final class Jobs {

    enum Kind {
        BIBLE("-story-bible", ".md"),
        TIMELINE("-timeline", ".md"),
        PROSE("-prose", ".md"),
        SCREENPLAY("-screenplay", ".fountain");

        private final String suffix;
        private final String extension;

        Kind(String suffix, String extension) {
            this.suffix = suffix;
            this.extension = extension;
        }
    }

    private static final String CORRECTIONS_TEMPLATE = """
            # Your fixes, used by the story bible, timeline and screenplay. Lines starting with # are
            # ignored, so remove the # in front of a line to switch it on.
            #
            # The same person or thing everywhere:
            # Warrior = William Berneth
            #
            # Only in one chapter (also separates two people who share a name):
            # Chapter 9: The old man = One-eyed man
            #
            # Something the AI should know:
            # note: In chapter 2, the sister on the beach is a dream.
            """;

    final Path input;
    final List<Chapter> chapters;
    private final String base;
    private final String model;
    private Path correctionsFile;

    Jobs(Path input, String model, Path correctionsFile) throws IOException {
        this.input = input;
        this.model = model;
        this.correctionsFile = correctionsFile;
        String name = input.getFileName().toString();
        this.base = name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name;
        this.chapters = ChapterSplitter.split(DocumentReader.read(input));
        if (chapters.stream().mapToInt(Chapter::words).sum() == 0) {
            throw new IOException("No text found in " + input);
        }
    }

    void printSummary(boolean everyChapter) {
        int words = chapters.stream().mapToInt(Chapter::words).sum();
        System.out.printf(Locale.US, "%s: %,d words in %d chapters/sections%n",
                input.getFileName(), words, chapters.size());
        if (everyChapter) {
            chapters.forEach(c -> System.out.printf(Locale.US, "  %-40s %,7d words %s%n",
                    c.title(), c.words(), c.pages()));
        }
    }

    /** Where a report goes by default: next to the story. only is a chapter number, or 0 for all. */
    Path output(Kind kind, int only) {
        return input.resolveSibling(base + (only > 0 ? "-chapter-" + only : "") + kind.suffix + kind.extension);
    }

    /** Creates one report. only is a chapter number, or 0 for the whole story. */
    void run(Kind kind, int only, Path out) throws IOException {
        if (only < 0 || only > chapters.size()) {
            throw new IllegalArgumentException("There are " + chapters.size() + " chapters/sections.");
        }
        if (out == null) out = output(kind, only);
        if (out.toAbsolutePath().normalize().equals(input.toAbsolutePath().normalize())) {
            throw new IllegalArgumentException("The report must not overwrite your story.");
        }
        List<Chapter> chosen = only > 0 ? List.of(chapters.get(only - 1)) : chapters;
        String done = "Done";
        String text = switch (kind) {
            case PROSE -> ProseReport.markdown(base, chosen);
            case TIMELINE -> new Timeline(llm(), corrections()).markdown(base, chosen);
            case SCREENPLAY -> {
                var converter = new ScreenplayConverter(llm(), corrections());
                String script = converter.convert(base, chosen);
                done = "Done (" + converter.summary() + ")";
                yield script;
            }
            case BIBLE -> {
                Corrections corrections = corrections();
                var bible = new StoryAnalyzer(llm(), corrections).analyze(chosen);
                corrections.unused().forEach(
                        line -> System.out.println("Note: this correction matched nothing: " + line));
                yield ReportWriter.markdown(base, bible);
            }
        };
        save(out, text);
        System.out.println(done + ": " + out);
    }

    /** The corrections file in use, creating a starter one next to the story if there is none. */
    Path ensureCorrectionsFile() throws IOException {
        if (correctionsFile == null) {
            Path file = input.resolveSibling(base + "-corrections.txt");
            if (!Files.exists(file)) Files.writeString(file, CORRECTIONS_TEMPLATE);
            return file;
        }
        return correctionsFile;
    }

    private Corrections corrections() throws IOException {
        Path file = correctionsFile != null ? correctionsFile : input.resolveSibling(base + "-corrections.txt");
        if (correctionsFile == null && !Files.exists(file)) return Corrections.none();
        System.out.println("Using corrections from " + file);
        return Corrections.read(file);
    }

    private Llm llm() {
        return new CachingLlm(new OllamaLlm(model), input.resolveSibling(".storybible-cache"), model);
    }

    /** Never throws away an earlier version: you may have edited it by hand. */
    static void save(Path out, String text) throws IOException {
        if (Files.exists(out) && !Files.readString(out).equals(text)) {
            Path folder = out.resolveSibling("previous");
            Files.createDirectories(folder);
            String name = out.getFileName().toString();
            int dot = name.lastIndexOf('.');
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));
            Path kept = folder.resolve((dot < 0 ? name : name.substring(0, dot)) + "-" + stamp
                    + (dot < 0 ? "" : name.substring(dot)));
            Files.move(out, kept);
            System.out.println("The earlier version was moved to " + kept);
        }
        Files.writeString(out, text);
    }
}
