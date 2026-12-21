package storybible.reader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFStyle;

/** Turns any supported file into a list of paragraphs. Shared by every kind of analysis. */
public final class DocumentReader {

    private DocumentReader() {}

    public static List<Block> read(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        String ext = name.substring(name.lastIndexOf('.') + 1);
        return switch (ext) {
            case "txt", "text" -> plain(readText(file), false);
            case "md", "markdown" -> plain(readText(file), true);
            case "docx" -> docx(file);
            case "pdf" -> pdf(file);
            case "pages" -> pages(file);
            default -> throw new IOException("Unsupported file type ." + ext
                    + " (supported: .txt .md .docx .pdf .pages)");
        };
    }

    private static String readText(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        try {
            String s = StandardCharsets.UTF_8.newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
            return s.startsWith("\uFEFF") ? s.substring(1) : s;
        } catch (CharacterCodingException e) {
            return new String(bytes, Charset.forName("windows-1252"));
        }
    }

    /** Every non-blank line is a paragraph, which suits manuscripts typed with one line per paragraph. */
    static List<Block> plain(String text, boolean markdown) {
        List<Block> blocks = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String t = line.strip();
            if (t.isEmpty()) continue;
            boolean heading = markdown && t.matches("#{1,6}\\s+.*");
            if (heading) t = t.replaceFirst("^#{1,6}\\s+", "").replaceFirst("\\s+#+$", "");
            blocks.add(new Block(t, heading, 0));
        }
        return blocks;
    }

    private static List<Block> docx(Path file) throws IOException {
        List<Block> blocks = new ArrayList<>();
        try (InputStream in = Files.newInputStream(file); XWPFDocument doc = new XWPFDocument(in)) {
            for (XWPFParagraph p : doc.getParagraphs()) {
                String text = p.getText().strip();
                if (text.isEmpty()) continue;
                String style = "";
                if (p.getStyleID() != null && doc.getStyles() != null) {
                    XWPFStyle s = doc.getStyles().getStyle(p.getStyleID());
                    style = s != null && s.getName() != null ? s.getName() : p.getStyleID();
                }
                boolean heading = style.toLowerCase(Locale.ROOT).startsWith("heading");
                blocks.add(new Block(text, heading, 0));
            }
        }
        return blocks;
    }

    /** PDFs only store lines, so lines are grouped back into paragraphs page by page. */
    private static List<Block> pdf(Path file) throws IOException {
        List<Block> blocks = new ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(file.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setParagraphStart("\u0001");
            for (int page = 1; page <= doc.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                StringBuilder paragraph = new StringBuilder();
                for (String raw : stripper.getText(doc).split("\\R")) {
                    boolean starts = raw.indexOf('\u0001') >= 0;
                    String line = raw.replace("\u0001", "").strip();
                    // A heading line must stay on its own so chapters can be found.
                    boolean heading = line.matches("(?i)(chapter|part|prologue|epilogue|interlude)\\b.{0,60}");
                    if (starts || heading || line.isEmpty()) flush(blocks, paragraph, page);
                    // Page footers such as "37" or "37 of 105", which Pages exports as "of 37 105".
                    if (line.matches("(?i)(page )?\\d{1,4}( ?(of|/) ?\\d{1,4})?|of \\d{1,4} \\d{1,4}")) continue;
                    if (!line.isEmpty()) paragraph.append(paragraph.length() > 0 ? " " : "").append(line);
                    if (heading) flush(blocks, paragraph, page);
                }
                flush(blocks, paragraph, page);
            }
        }
        if (blocks.isEmpty()) {
            throw new IOException("No text found in this PDF. Scanned (image-only) PDFs are not supported yet.");
        }
        return blocks;
    }

    private static void flush(List<Block> blocks, StringBuilder paragraph, int page) {
        if (paragraph.length() > 0) blocks.add(new Block(paragraph.toString(), false, page));
        paragraph.setLength(0);
    }

    /** Asks the Pages app to export a temporary copy to PDF, so the original is never touched. */
    private static List<Block> pages(Path file) throws IOException {
        if (!System.getProperty("os.name").startsWith("Mac")) {
            throw new IOException(".pages files need a Mac with Pages. Export to .docx or .pdf instead.");
        }
        Path dir = Files.createTempDirectory("storybible");
        try {
            Path copy = dir.resolve("storybible-temp-copy.pages");
            try (Stream<Path> walk = Files.walk(file)) { // old .pages files are folders
                for (Path p : walk.toList()) Files.copy(p, copy.resolve(file.relativize(p).toString()));
            }
            Path out = dir.resolve("export.pdf");
            // Pages is sandboxed and ignores a script's "open" for temporary files; macOS "open" works.
            new ProcessBuilder("open", "-g", "-a", "Pages", copy.toString()).inheritIO().start().waitFor();
            Process process = new ProcessBuilder("osascript",
                    "-e", "on run argv",
                    "-e", "set outFile to POSIX file (item 1 of argv)",
                    "-e", "tell application \"Pages\"",
                    // The document takes a moment to load, so wait for it to show up by name.
                    "-e", "set d to missing value",
                    "-e", "repeat 90 times",
                    "-e", "set found to (every document whose name starts with \"storybible-temp-copy\")",
                    "-e", "if (count of found) > 0 then",
                    "-e", "set d to item 1 of found",
                    "-e", "exit repeat",
                    "-e", "end if",
                    "-e", "delay 1",
                    "-e", "end repeat",
                    "-e", "if d is missing value then error \"Pages did not open the document. "
                            + "Look for a message waiting in the Pages window.\"",
                    "-e", "export d to outFile as PDF",
                    "-e", "close d saving no",
                    "-e", "end tell",
                    "-e", "end run",
                    out.toString())
                    .redirectErrorStream(true)
                    .redirectOutput(dir.resolve("log.txt").toFile())
                    .start();
            if (!process.waitFor(2, TimeUnit.MINUTES)) {
                process.destroy();
                throw new IOException("Pages did not finish exporting. Export to .docx or .pdf by hand instead.");
            }
            if (process.exitValue() != 0 || !Files.exists(out)) {
                String log = Files.readString(dir.resolve("log.txt")).strip();
                String hint = log.contains("-1743")
                        ? "Allow your terminal to control Pages in System Settings > Privacy & Security > Automation."
                        : "You can also export it from Pages to Word (File > Export To > Word) and use the .docx.";
                throw new IOException("Pages could not export this file: " + log + "\n" + hint);
            }
            return pdf(out);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while waiting for Pages", e);
        } finally {
            try (Stream<Path> walk = Files.walk(dir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }
}
