package uz.testgenerator.ai;

import java.util.List;

/** AI modelga murojaat. Asosiy amalga oshirish: {@link AnthropicQuestionGenerator}; testlarda soxta bean ishlatiladi. */
public interface AiQuestionGenerator {

    /** API kaliti sozlanganmi. Sozlanmagan bo'lsa, AI sahifasi "hali ulanmagan" deb ko'rsatadi. */
    boolean isConfigured();

    /** @throws AiGenerationException foydalanuvchiga ko'rsatiladigan xabar bilan */
    Result generate(Request request);

    /** PDF yoki rasm: {@code mediaType} "application/pdf", "image/png", "image/jpeg", "image/webp". */
    record Attachment(byte[] data, String mediaType) {}

    record Request(boolean deep, String userText, Attachment attachment, int questionCount) {}

    record RawQuestion(String text, List<String> options, int correctIndex, String difficulty) {}

    record Result(List<RawQuestion> questions, String model, long inputTokens, long outputTokens) {}
}
