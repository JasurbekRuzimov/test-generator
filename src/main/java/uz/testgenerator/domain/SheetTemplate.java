package uz.testgenerator.domain;

/** Chop etiladigan test varag'i shabloni. {@link #pro} bo'lsa, faqat Pro tarifda. */
public enum SheetTemplate {
    CLASSIC("Klassik", "1 ustun, an'anaviy maktab ko'rinishi", false, 12, 1, OptionLayout.INLINE),
    COMPACT("Ixcham 2 ustun", "Qog'ozni tejaydi: ko'p savol 1 varaqda", false, 10, 2, OptionLayout.GRID),
    MODERN("Zamonaviy", "Logo, rangli sarlavha, maktab nomi", true, 11, 2, OptionLayout.GRID),
    OLYMPIAD("Olimpiada + javoblar varaqasi", "Doirachali alohida javob varaqasi", true, 10, 2, OptionLayout.GRID);

    private final String title;
    private final String description;
    private final boolean pro;
    private final int defaultFontSize;
    private final int defaultColumns;
    private final OptionLayout defaultOptionLayout;

    SheetTemplate(String title, String description, boolean pro, int defaultFontSize, int defaultColumns,
                  OptionLayout defaultOptionLayout) {
        this.title = title;
        this.description = description;
        this.pro = pro;
        this.defaultFontSize = defaultFontSize;
        this.defaultColumns = defaultColumns;
        this.defaultOptionLayout = defaultOptionLayout;
    }

    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public boolean isPro() { return pro; }
    public int getDefaultFontSize() { return defaultFontSize; }
    public int getDefaultColumns() { return defaultColumns; }
    public OptionLayout getDefaultOptionLayout() { return defaultOptionLayout; }
    public String getKey() { return name().toLowerCase(); }

    /** Javob variantlarining joylashuvi. */
    public enum OptionLayout {
        STACKED("Ustma-ust", 1), GRID("2 × 2", 2), INLINE("Bir qatorda", 4);

        private final String title;
        private final int perRow;

        OptionLayout(String title, int perRow) {
            this.title = title;
            this.perRow = perRow;
        }

        public String getTitle() { return title; }
        public int getPerRow() { return perRow; }
    }
}
