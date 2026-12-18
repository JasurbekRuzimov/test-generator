package uz.testgenerator.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code app.ai.*} sozlamalari. API kaliti {@code ANTHROPIC_API_KEY} environment variable'idan olinadi;
 * u bo'lmasa AI funksiyasi o'chiq turadi, qolgan hamma narsa ishlayveradi.
 */
@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(
    String apiKey,
    String model,
    String deepModel,
    int freeRequestsPerMonth,
    int freeMaxQuestions,
    int proRequestsPerMonth,
    int proMaxQuestions,
    int proDeepPerMonth,
    int maxPdfPages,
    int maxTextChars,
    int maxRegenerationsPerDraft,
    int timeoutSeconds
) {
    public AiProperties {
        if (apiKey == null) apiKey = "";
        if (model == null || model.isBlank()) model = "claude-haiku-5-5";
        if (deepModel == null || deepModel.isBlank()) deepModel = "claude-sonnet-5-5";
        if (freeRequestsPerMonth <= 0) freeRequestsPerMonth = 3;
        if (freeMaxQuestions <= 0) freeMaxQuestions = 20;
        if (proRequestsPerMonth <= 0) proRequestsPerMonth = 100;
        if (proMaxQuestions <= 0) proMaxQuestions = 50;
        if (proDeepPerMonth <= 0) proDeepPerMonth = 10;
        if (maxPdfPages <= 0) maxPdfPages = 30;
        if (maxTextChars <= 0) maxTextChars = 15000;
        if (maxRegenerationsPerDraft <= 0) maxRegenerationsPerDraft = 30;
        if (timeoutSeconds <= 0) timeoutSeconds = 180;
    }
}
