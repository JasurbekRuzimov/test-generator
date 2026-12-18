package uz.testgenerator.ai;

public enum AiLanguage {
    UZ_LATN("O'zbekcha", "Uzbek in the Latin script. Write o' and g' with a plain ASCII apostrophe (o', g'), never with ‘ or ʻ"),
    UZ_CYRL("Ўзбекча (кирилл)", "Uzbek in the Cyrillic script"),
    RU("Русский", "Russian"),
    EN("English", "English");

    private final String label;
    private final String promptName;

    AiLanguage(String label, String promptName) {
        this.label = label;
        this.promptName = promptName;
    }

    public String getLabel() { return label; }
    public String promptName() { return promptName; }
}
