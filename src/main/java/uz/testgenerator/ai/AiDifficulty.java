package uz.testgenerator.ai;

public enum AiDifficulty {
    EASY("Oson", "easy"),
    MEDIUM("O'rta", "medium"),
    HARD("Qiyin", "hard"),
    MIXED("Aralash", "mixed: roughly 30% easy, 50% medium, 20% hard");

    private final String label;
    private final String promptName;

    AiDifficulty(String label, String promptName) {
        this.label = label;
        this.promptName = promptName;
    }

    public String getLabel() { return label; }
    public String promptName() { return promptName; }

    /** Bitta savolning qiyinligi ("easy" / "medium" / "hard") uchun o'zbekcha nom. */
    public static String labelOf(String level) {
        if (level == null) return MEDIUM.label;
        return switch (level.toLowerCase()) {
            case "easy" -> EASY.label;
            case "hard" -> HARD.label;
            default -> MEDIUM.label;
        };
    }
}
