package uz.testgenerator.ai;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Qoralamadagi bitta savol (ai_drafts.questions_json ichida saqlanadi).
 *
 * @param correct    to'g'ri javob indeksi, 0..3 (A..D)
 * @param difficulty easy / medium / hard
 * @param similarTo  o'qituvchining shu savolga o'xshash savoli bor test nomi (ogohlantirish uchun)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AiQuestion(String text, List<String> options, int correct, String difficulty, String similarTo) {

    public AiQuestion withSimilarTo(String testTitle) {
        return new AiQuestion(text, options, correct, difficulty, testTitle);
    }

    public String difficultyLabel() {
        return AiDifficulty.labelOf(difficulty);
    }
}
