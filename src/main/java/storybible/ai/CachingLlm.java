package storybible.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Saves answers on disk, so re-running only pays for chapters that changed. */
public final class CachingLlm implements Llm {
    private final Llm inner;
    private final Path dir;
    private final String model;
    private final ObjectMapper json = new ObjectMapper();

    public CachingLlm(Llm inner, Path dir, String model) {
        this.inner = inner;
        this.dir = dir;
        this.model = model;
    }

    @Override
    public <T> T ask(String instructions, String content, Class<T> answerType) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            for (String s : new String[] {model, instructions, content, answerType.getName()}) {
                sha.update(s.getBytes(StandardCharsets.UTF_8));
                sha.update((byte) 0);
            }
            Path file = dir.resolve(HexFormat.of().formatHex(sha.digest()) + ".json");
            if (Files.exists(file)) {
                try {
                    return json.readValue(file.toFile(), answerType);
                } catch (IOException outdated) {
                    Files.delete(file); // written by an older version: ask again
                }
            }
            T answer = inner.ask(instructions, content, answerType);
            Files.createDirectories(dir);
            json.writeValue(file.toFile(), answer);
            return answer;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
