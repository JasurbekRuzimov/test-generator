package uz.testgenerator.domain;

/** Anti-cheating jurnali uchun hodisalar. */
public enum ExamEventType {
    FULLSCREEN_EXIT(true),
    TAB_HIDDEN(true),
    COPY_ATTEMPT(false);

    /** Qoidabuzarlik hisobiga kiradimi (chegaraga yetganda test yakunlanadi). */
    private final boolean violation;

    ExamEventType(boolean violation) { this.violation = violation; }

    public boolean isViolation() { return violation; }
}
