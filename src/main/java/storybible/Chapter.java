package storybible;

import java.util.List;
import storybible.reader.Block;

public record Chapter(String title, List<Block> blocks) {
    public String text() {
        return String.join("\n\n", blocks.stream().map(Block::text).toList());
    }

    public int words() {
        return blocks.stream().mapToInt(b -> b.text().split("\\s+").length).sum();
    }

    /** "p. 3-9", or empty when the source format has no fixed pages. */
    public String pages() {
        if (blocks.isEmpty() || blocks.get(0).page() == 0) return "";
        int first = blocks.get(0).page();
        int last = blocks.get(blocks.size() - 1).page();
        return first == last ? "p. " + first : "pp. " + first + "-" + last;
    }
}
