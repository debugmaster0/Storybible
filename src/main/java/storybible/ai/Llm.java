package storybible.ai;

/** The only door to an AI model. Ask a question, get back a filled-in Java record. */
public interface Llm {
    <T> T ask(String instructions, String content, Class<T> answerType);
}
