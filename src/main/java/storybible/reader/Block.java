package storybible.reader;

/** One paragraph of a document. page is 0 when the format has no fixed pages. */
public record Block(String text, boolean heading, int page) {}
