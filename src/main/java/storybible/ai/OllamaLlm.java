package storybible.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Talks to Ollama on this computer only, so the story never leaves it. */
public final class OllamaLlm implements Llm {
    private static final URI CHAT = URI.create("http://127.0.0.1:11434/api/chat");
    /** How much text (in tokens) the model can hold: question plus answer. Ollama's default is too small. */
    private static final int CONTEXT = 16384;

    private final String model;
    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    public OllamaLlm(String model) {
        this.model = model;
    }

    @Override
    public <T> T ask(String instructions, String content, Class<T> answerType) {
        ObjectNode schema = JsonSchema.of(answerType);
        ObjectNode body = json.createObjectNode().put("model", model).put("stream", false).put("think", false);
        body.set("format", schema);
        body.putObject("options").put("temperature", 0).put("num_ctx", CONTEXT).put("num_predict", 8000);
        var messages = body.putArray("messages");
        messages.addObject().put("role", "system")
                .put("content", instructions + "\n\nAnswer as JSON matching this schema:\n" + schema);
        messages.addObject().put("role", "user").put("content", content);
        try {
            HttpRequest request = HttpRequest.newBuilder(CHAT)
                    .timeout(Duration.ofMinutes(30))
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Ollama error " + response.statusCode() + ": " + response.body()
                        + (response.statusCode() == 404 ? "\nDownload the model with: ollama pull " + model : ""));
            }
            JsonNode reply = json.readTree(response.body());
            // Ollama silently drops text that does not fit, which would mean missing characters.
            if (reply.path("prompt_eval_count").asInt() >= CONTEXT - 1) {
                throw new IllegalStateException("A piece of the document was too large for the model.");
            }
            if (reply.path("done_reason").asText().equals("length")) {
                throw new IllegalStateException("The model's answer was cut off (too long).");
            }
            return json.readValue(reply.path("message").path("content").asText(), answerType);
        } catch (ConnectException e) {
            throw new IllegalStateException("Ollama is not running. Start it with: ollama serve");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted", e);
        }
    }
}
