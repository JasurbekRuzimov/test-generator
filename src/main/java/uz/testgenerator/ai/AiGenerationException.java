package uz.testgenerator.ai;

/** Foydalanuvchiga ko'rsatiladigan xato: limit, noto'g'ri fayl, AI javob bermadi va hokazo. */
public class AiGenerationException extends RuntimeException {
    public AiGenerationException(String message) {
        super(message);
    }

    public AiGenerationException(String message, Throwable cause) {
        super(message, cause);
    }
}
