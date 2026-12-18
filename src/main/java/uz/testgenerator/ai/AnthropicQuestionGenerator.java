package uz.testgenerator.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.errors.OverloadedException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.models.messages.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Claude orqali savol yaratish (rasmiy Anthropic Java SDK).
 * Oddiy so'rovlar {@code app.ai.model} (Claude Haiku 5.5), "Chuqur rejim" {@code app.ai.deep-model} (Claude Sonnet 5.5).
 * Javob JSON sxema bo'yicha (structured outputs) qaytadi, shuning uchun matnni "qirqib olish" shart emas.
 */
@Component
public class AnthropicQuestionGenerator implements AiQuestionGenerator {

    private static final Logger log = LoggerFactory.getLogger(AnthropicQuestionGenerator.class);

    static final String SYSTEM_PROMPT = """
        You write multiple-choice test questions for school and learning-center teachers in Uzbekistan.
        Every question has exactly 4 answer options and exactly one correct answer.

        Rules:
        - Questions must be factually correct and unambiguous. The correct option must be clearly right, and each \
        other option clearly wrong to someone who knows the material, yet plausible to someone who does not.
        - Options are short and similar in length and style. Never use "all of the above", "none of the above" or \
        duplicate options.
        - Spread the position of the correct answer evenly across the 4 options.
        - Do not number the questions and do not prefix options with letters.
        - No two questions may test the same fact.
        - Plain text only. Write formulas inline (for example x^2 + 3x = 0, H2O, CO2).
        - Rate each question as easy, medium or hard for the stated level.
        - When a source text or document is given, use only facts from it.
        - Write the questions and options in the language the request asks for.
        """;

    /** Model javobining JSON sxemasi. */
    private static final Map<String, Object> SCHEMA = Map.of(
        "type", "object",
        "additionalProperties", false,
        "required", List.of("questions"),
        "properties", Map.of(
            "questions", Map.of(
                "type", "array",
                "items", Map.of(
                    "type", "object",
                    "additionalProperties", false,
                    "required", List.of("text", "options", "correct_index", "difficulty"),
                    "properties", Map.of(
                        "text", Map.of("type", "string"),
                        "options", Map.of("type", "array", "items", Map.of("type", "string")),
                        "correct_index", Map.of("type", "integer", "description", "0-based index of the correct option"),
                        "difficulty", Map.of("type", "string", "enum", List.of("easy", "medium", "hard"))
                    )
                )
            )
        )
    );

    private final AiProperties props;
    private final ObjectMapper objectMapper;
    private final AnthropicClient client;

    public AnthropicQuestionGenerator(AiProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
        this.client = props.apiKey().isBlank() ? null : AnthropicOkHttpClient.builder()
            .apiKey(props.apiKey())
            .timeout(Duration.ofSeconds(props.timeoutSeconds()))
            .build();
    }

    @Override
    public boolean isConfigured() {
        return client != null;
    }

    @Override
    public Result generate(Request request) {
        if (client == null) throw new AiGenerationException("AI hali ulanmagan. Administrator ANTHROPIC_API_KEY ni sozlashi kerak.");

        String model = request.deep() ? props.deepModel() : props.model();

        List<ContentBlockParam> content = new ArrayList<>();
        if (request.attachment() != null) content.add(attachmentBlock(request.attachment()));
        content.add(ContentBlockParam.ofText(TextBlockParam.builder().text(request.userText()).build()));

        JsonOutputFormat.Schema.Builder schema = JsonOutputFormat.Schema.builder();
        SCHEMA.forEach((k, v) -> schema.putAdditionalProperty(k, JsonValue.from(v)));

        MessageCreateParams params = MessageCreateParams.builder()
            .model(model)
            // ~250 token bir savolga + fikrlash uchun zaxira
            .maxTokens(Math.min(64000L, 8000L + request.questionCount() * 400L))
            .system(SYSTEM_PROMPT)
            .outputConfig(OutputConfig.builder()
                .effort(request.deep() ? OutputConfig.Effort.HIGH : OutputConfig.Effort.MEDIUM)
                .format(JsonOutputFormat.builder().schema(schema.build()).build())
                .build())
            .addUserMessageOfContentBlockParams(content)
            .build();

        Message response;
        try {
            response = client.messages().create(params);
        } catch (UnauthorizedException | PermissionDeniedException e) {
            log.error("Anthropic API kaliti ishlamadi", e);
            throw new AiGenerationException("AI kaliti noto'g'ri yoki faol emas. Administratorga murojaat qiling.", e);
        } catch (RateLimitException | OverloadedException e) {
            throw new AiGenerationException("AI hozir band. Bir daqiqadan keyin qayta urinib ko'ring.", e);
        } catch (AnthropicServiceException e) {
            log.error("Anthropic API xatosi: {}", e.getMessage());
            throw new AiGenerationException("AI so'rovni bajara olmadi. Birozdan keyin qayta urinib ko'ring.", e);
        } catch (AnthropicIoException e) {
            log.error("Anthropic API'ga ulanib bo'lmadi", e);
            throw new AiGenerationException("AI xizmatiga ulanib bo'lmadi. Internetni tekshirib, qayta urinib ko'ring.", e);
        }

        StopReason stop = response.stopReason().orElse(null);
        if (StopReason.REFUSAL.equals(stop)) {
            throw new AiGenerationException("AI bu so'rov bo'yicha savol tuzmadi. Mavzuni boshqacha yozib ko'ring.");
        }
        if (StopReason.MAX_TOKENS.equals(stop)) {
            throw new AiGenerationException("Javob juda uzun bo'lib ketdi. Kamroq savol so'rab ko'ring.");
        }

        String json = response.content().stream()
            .flatMap(b -> b.text().stream())
            .map(TextBlock::text)
            .collect(Collectors.joining());

        List<RawQuestion> questions = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(json);
            for (JsonNode q : root.path("questions")) {
                List<String> options = new ArrayList<>();
                q.path("options").forEach(o -> options.add(o.asText()));
                questions.add(new RawQuestion(q.path("text").asText(), options,
                    q.path("correct_index").asInt(-1), q.path("difficulty").asText("medium")));
            }
        } catch (Exception e) {
            log.error("AI javobini o'qib bo'lmadi: {}", json, e);
            throw new AiGenerationException("AI javobini o'qib bo'lmadi. Qayta urinib ko'ring.", e);
        }

        Usage usage = response.usage();
        return new Result(questions, model, usage.inputTokens(), usage.outputTokens());
    }

    private static ContentBlockParam attachmentBlock(Attachment a) {
        String data = Base64.getEncoder().encodeToString(a.data());
        if ("application/pdf".equals(a.mediaType())) {
            return ContentBlockParam.ofDocument(DocumentBlockParam.builder()
                .source(Base64PdfSource.builder().data(data).build())
                .build());
        }
        return ContentBlockParam.ofImage(ImageBlockParam.builder()
            .source(Base64ImageSource.builder()
                .data(data)
                .mediaType(Base64ImageSource.MediaType.of(a.mediaType()))
                .build())
            .build());
    }
}
