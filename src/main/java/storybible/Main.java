package storybible;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Main {

    private static final String USAGE = """
            Usage: storybible                      menu
                   storybible <story> [options]    make one report (story bible unless told otherwise)

              <story>         a .txt, .md, .docx, .pdf or .pages file
              --timeline      when and where things happen
              --prose         overused words, long sentences and other habits; no AI
              -sp             screenplay
              --chapter <n>   only the n-th chapter/section, as listed by --dry-run
              --corrections <file>  your fixes (default: <name>-corrections.txt, if it exists)
              --out <file>    where to write (default: next to the story)
              --model <name>  Ollama model to use (default: gemma4:12b)
              --dry-run       show the chapters found; no AI model is used""";

    private static final String DEFAULT_MODEL = "gemma4:12b";

    public static void main(String[] args) {
        System.exit(run(args));
    }

    static int run(String[] args) {
        Path input = null;
        Path output = null;
        Path corrections = null;
        String model = DEFAULT_MODEL;
        Jobs.Kind kind = null;
        boolean dryRun = false;
        int only = 0;
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            boolean hasValue = i + 1 < args.length;
            Jobs.Kind asked = switch (a) {
                case "-sp", "--screenplay" -> Jobs.Kind.SCREENPLAY;
                case "--timeline" -> Jobs.Kind.TIMELINE;
                case "--prose" -> Jobs.Kind.PROSE;
                default -> null;
            };
            if (asked != null && kind == null) kind = asked;
            else if (a.equals("--dry-run")) dryRun = true;
            else if (a.equals("--out") && hasValue) output = Path.of(args[++i]);
            else if (a.equals("--corrections") && hasValue) corrections = Path.of(args[++i]);
            else if (a.equals("--model") && hasValue) model = args[++i];
            else if (a.equals("--chapter") && hasValue && args[i + 1].matches("[1-9]\\d{0,3}")) {
                only = Integer.parseInt(args[++i]);
            } else if (!a.startsWith("-") && input == null) input = Path.of(a);
            else return usage();
        }

        try {
            if (input == null) {
                // With no file, only the model can be chosen; everything else is asked in the menu.
                if (kind != null || dryRun || output != null || corrections != null || only > 0) return usage();
                Menu.start(model);
                return 0;
            }
            if (!Files.exists(input)) {
                System.err.println("File not found: " + input);
                return 1;
            }
            Jobs jobs = new Jobs(input, model, corrections);
            jobs.printSummary(dryRun);
            if (!dryRun) jobs.run(kind == null ? Jobs.Kind.BIBLE : kind, only, output);
            return 0;
        } catch (IOException | RuntimeException e) {
            System.err.println("Error: " + e.getMessage());
            return 1;
        }
    }

    private static int usage() {
        System.err.println(USAGE);
        return 2;
    }
}
