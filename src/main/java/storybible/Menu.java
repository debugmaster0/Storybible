package storybible;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** The interactive mode: pick a story, then pick what to make from it. */
final class Menu {

    private static final String CHOICES = """

              1) All: story bible, timeline, prose report and corrections file
              2) Story bible (summary, characters, locations, chapters)
              3) Timeline
              4) Prose report (quick, no AI)
              5) Corrections
              6) Screenplay
              7) Choose another story
              0) Quit""";

    private final BufferedReader in;
    private final String model;

    Menu(BufferedReader in, String model) {
        this.in = in;
        this.model = model;
    }

    static void start(String model) throws IOException {
        new Menu(new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)), model).run();
    }

    void run() throws IOException {
        Jobs jobs = pickStory();
        while (jobs != null) {
            System.out.println(CHOICES);
            String choice = ask("Choose: ");
            if (choice == null || choice.equals("0")) return;
            try {
                switch (choice) {
                    case "1" -> {
                        System.out.println("Corrections file: " + jobs.ensureCorrectionsFile());
                        jobs.run(Jobs.Kind.PROSE, 0, null);
                        jobs.run(Jobs.Kind.BIBLE, 0, null);
                        jobs.run(Jobs.Kind.TIMELINE, 0, null);
                    }
                    case "2" -> jobs.run(Jobs.Kind.BIBLE, 0, null);
                    case "3" -> jobs.run(Jobs.Kind.TIMELINE, 0, null);
                    case "4" -> jobs.run(Jobs.Kind.PROSE, 0, null);
                    case "5" -> corrections(jobs);
                    case "6" -> screenplay(jobs);
                    case "7" -> {
                        Jobs next = pickStory();
                        if (next != null) jobs = next;
                    }
                    default -> System.out.println("Type a number from the list.");
                }
            } catch (IOException | RuntimeException e) {
                // A failed job should not close the menu.
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    private void screenplay(Jobs jobs) throws IOException {
        jobs.printSummary(true);
        String answer = ask("Chapter number from the top of this list (1 = first), or Return for the whole story: ");
        if (answer == null) return;
        if (!answer.isEmpty() && !answer.matches("[1-9]\\d{0,3}")) {
            System.out.println("That is not a chapter number.");
            return;
        }
        jobs.run(Jobs.Kind.SCREENPLAY, answer.isEmpty() ? 0 : Integer.parseInt(answer), null);
    }

    private void corrections(Jobs jobs) throws IOException {
        Path file = jobs.ensureCorrectionsFile();
        System.out.println("Corrections file: " + file);
        if (yes("Open it to edit now? [y/N] ")) {
            new ProcessBuilder("open", "-t", file.toString()).inheritIO().start();
            if (ask("Save your changes, then press Return.") == null) return;
        }
        List<Jobs.Kind> existing = new ArrayList<>();
        for (Jobs.Kind kind : List.of(Jobs.Kind.BIBLE, Jobs.Kind.TIMELINE, Jobs.Kind.SCREENPLAY)) {
            if (Files.exists(jobs.output(kind, 0))) existing.add(kind);
        }
        if (existing.isEmpty()) {
            System.out.println("Your corrections will be used the next time you make a report.");
            return;
        }
        String names = String.join(", ", existing.stream()
                .map(k -> k.name().toLowerCase(Locale.ROOT).replace("bible", "story bible")).toList());
        System.out.println("Updating remakes: " + names + ". Renames are quick; new notes can take a long time.");
        if (yes("Update them now? [y/N] ")) {
            for (Jobs.Kind kind : existing) jobs.run(kind, 0, null);
        }
    }

    /** Offers story files found here and one folder up, or takes a typed or dragged-in path. */
    private Jobs pickStory() throws IOException {
        List<Path> found = new ArrayList<>(stories(Path.of("")));
        found.addAll(stories(Path.of("..")));
        while (true) {
            System.out.println("\nWhich story?");
            for (int i = 0; i < found.size(); i++) {
                System.out.println("  " + (i + 1) + ") " + found.get(i));
            }
            String answer = ask((found.isEmpty() ? "" : "Type a number, or ") + "drag a file here (0 to cancel): ");
            if (answer == null || answer.equals("0")) return null;
            if (answer.isEmpty()) continue;
            Path path = answer.matches("\\d{1,3}") && Integer.parseInt(answer) <= found.size()
                    ? found.get(Integer.parseInt(answer) - 1) : cleanPath(answer);
            if (!Files.exists(path)) {
                System.out.println("File not found: " + path);
                continue;
            }
            try {
                Jobs jobs = new Jobs(path, model, null);
                jobs.printSummary(false);
                return jobs;
            } catch (IOException | RuntimeException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    static List<Path> stories(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder.toAbsolutePath())) {
            return files.map(f -> folder.resolve(f.getFileName()))
                    .filter(f -> isStory(f.getFileName().toString()))
                    .sorted().toList();
        }
    }

    /** Story formats, leaving out the reports this tool writes. */
    static boolean isStory(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return !lower.startsWith(".") && !lower.startsWith("~") && !lower.equals("readme.md")
                && lower.matches(".*\\.(txt|md|docx|pdf|pages)")
                && !lower.matches(".*-(story-bible(-v\\d+)?|timeline|prose|corrections)\\.(md|txt)");
    }

    /** Terminal drag-and-drop adds quotes or backslashes, and people type ~. */
    static Path cleanPath(String typed) {
        String s = typed.strip();
        if (s.length() > 1 && (s.startsWith("'") && s.endsWith("'") || s.startsWith("\"") && s.endsWith("\""))) {
            s = s.substring(1, s.length() - 1);
        } else {
            s = s.replaceAll("\\\\(.)", "$1");
        }
        if (s.startsWith("~/")) s = System.getProperty("user.home") + s.substring(1);
        return Path.of(s);
    }

    private boolean yes(String question) throws IOException {
        String answer = ask(question);
        return answer != null && answer.toLowerCase(Locale.ROOT).startsWith("y");
    }

    /** null means the input was closed (Ctrl-D). */
    private String ask(String question) throws IOException {
        System.out.print(question);
        System.out.flush();
        String line = in.readLine();
        return line == null ? null : line.strip();
    }
}
