package uz.testgenerator.service;

import uz.testgenerator.domain.SheetTemplate;
import uz.testgenerator.domain.SheetTemplate.OptionLayout;

import java.awt.Color;
import java.util.List;

/**
 * Bitta PDF variantni chizish uchun varaq sozlamalari.
 * Matn maydonlari null yoki bo'sh bo'lishi mumkin: unda varaqda chiqmaydi.
 */
public record SheetOptions(
    SheetTemplate template,
    String schoolName,
    String title,
    String className,
    String teacher,
    String duration,
    int fontSize,
    int columns,
    OptionLayout optionLayout,
    boolean studentFields,
    boolean answerSheet,
    boolean keyInVariant,
    String accentColor,
    byte[] logo
) {

    public static final List<Integer> FONT_SIZES = List.of(10, 11, 12, 14);
    /** Zamonaviy shablon uchun ranglar (birinchisi standart). */
    public static final List<String> ACCENT_COLORS = List.of("#5b3fd6", "#0e7490", "#15803d", "#b91c1c", "#111827");

    public SheetOptions {
        if (template == null) template = SheetTemplate.CLASSIC;
        if (!FONT_SIZES.contains(fontSize)) fontSize = template.getDefaultFontSize();
        if (columns != 1 && columns != 2) columns = template.getDefaultColumns();
        if (optionLayout == null) optionLayout = template.getDefaultOptionLayout();
        if (accentColor == null || !ACCENT_COLORS.contains(accentColor)) accentColor = ACCENT_COLORS.get(0);
    }

    /** Shablonning standart sozlamalari. */
    public static SheetOptions defaults(SheetTemplate t) {
        return new SheetOptions(t, null, null, null, null, null, t.getDefaultFontSize(), t.getDefaultColumns(),
            t.getDefaultOptionLayout(), true, false, false, null, null);
    }

    /** Olimpiada shablonida javoblar varaqasi doim bor. */
    public boolean hasAnswerSheet() {
        return template == SheetTemplate.OLYMPIAD || answerSheet;
    }

    public boolean hasLogo() {
        return logo != null && logo.length > 0;
    }

    public Color accent() {
        return Color.decode(accentColor);
    }

    public SheetOptions withoutProFeatures() {
        return new SheetOptions(template, schoolName, title, className, teacher, duration, fontSize, columns,
            optionLayout, studentFields, false, keyInVariant, null, null);
    }
}
