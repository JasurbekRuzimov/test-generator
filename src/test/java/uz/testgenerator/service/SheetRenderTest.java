package uz.testgenerator.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import uz.testgenerator.domain.SheetTemplate;
import uz.testgenerator.domain.SheetTemplate.OptionLayout;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Shablonlarni Spring'siz chizadi va natijani PDFBox bilan o'qib tekshiradi. */
class SheetRenderTest {

    private final PdfRenderService renderer = new PdfRenderService(new SheetFonts(), new AnswerSheetRenderer());
    private final SheetPreviewService previews = new SheetPreviewService(renderer);

    private static SheetOptions options(SheetTemplate t, boolean answerSheet, boolean keyInVariant) {
        SheetOptions d = SheetOptions.defaults(t);
        return new SheetOptions(t, "Chilonzor tumani 145-maktab", "Matematika nazorat ishi", "7-sinf", "Karimova D.",
            "40 daqiqa", d.fontSize(), d.columns(), d.optionLayout(), true, answerSheet, keyInVariant, null, null);
    }

    private static List<PdfRenderService.SheetQuestion> questions(int n) {
        List<PdfRenderService.SheetQuestion> all = new ArrayList<>();
        while (all.size() < n) all.addAll(SampleSheetData.questions());
        return all.subList(0, n);
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }

    private static int pages(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return doc.getNumberOfPages();
        }
    }

    @Test
    void everyTemplateRendersQuestionsHeaderAndVariant() throws IOException {
        for (SheetTemplate t : SheetTemplate.values()) {
            var r = renderer.renderVariantPdf("Matematika", 3, 4, questions(30), options(t, false, false));
            String text = text(r.pdfBytes());
            assertThat(text).as(t.name()).contains("Matematika nazorat ishi").contains("120 ning 35% ini toping.");
            assertThat(text).as(t.name()).containsIgnoringCase("variant");
            assertThat(text).as(t.name()).contains("3");
            assertThat(r.answerKeyText()).startsWith("1-C, 2-A");
            assertThat(r.pageLabels()).isNotEmpty().allMatch(l -> l.endsWith("-sahifa") || l.equals("Javoblar varaqasi"));
            dump(t.getKey() + ".pdf", r.pdfBytes());
        }
    }

    @Test
    void compactFitsThirtyQuestionsOnOnePage() throws IOException {
        var r = renderer.renderVariantPdf("Matematika", 1, 4, questions(30), options(SheetTemplate.COMPACT, false, false));
        assertThat(pages(r.pdfBytes())).isEqualTo(1);
    }

    @Test
    void olympiadAlwaysAddsAnswerSheetAndKeyPageIsOptional() throws IOException {
        var r = renderer.renderVariantPdf("Matematika", 2, 4, questions(20), options(SheetTemplate.OLYMPIAD, false, true));
        assertThat(r.pageLabels()).contains("Javoblar varaqasi", "Javob kaliti");
        assertThat(pages(r.pdfBytes())).isEqualTo(r.pageLabels().size());
        String text = text(r.pdfBytes());
        assertThat(text).contains("JAVOBLAR VARAQASI").contains("ISHTIROKCHI ID").contains("Javoblar kaliti");
        dump("olympiad-with-key.pdf", r.pdfBytes());
    }

    @Test
    void answerSheetHandlesManyQuestions() throws IOException {
        var r = renderer.renderVariantPdf("Katta test", 1, 2, questions(100),
            options(SheetTemplate.CLASSIC, true, false));
        assertThat(r.pageLabels()).last().isEqualTo("Javoblar varaqasi");
        dump("classic-100.pdf", r.pdfBytes());
    }

    @Test
    void layoutsColumnsAndFontSizesAllRender() throws IOException {
        for (OptionLayout layout : OptionLayout.values()) {
            for (int cols = 1; cols <= 2; cols++) {
                for (int fs : SheetOptions.FONT_SIZES) {
                    SheetOptions o = new SheetOptions(SheetTemplate.MODERN, null, null, null, null, null, fs, cols,
                        layout, false, false, false, "#15803d", null);
                    var r = renderer.renderVariantPdf("Test", 1, 1, questions(12), o);
                    assertThat(text(r.pdfBytes())).contains("Test");
                }
            }
        }
    }

    @Test
    void answerKeyPdfListsEveryVariant() throws IOException {
        byte[] pdf = renderer.renderAnswerKeyPdf("Fizika", Map.of(1, "1-A, 2-B", 2, "1-C, 2-D"));
        String text = text(pdf);
        assertThat(text).contains("Javoblar kaliti — Fizika").contains("Var.");
        assertThat(PdfRenderService.parseKey("1-A, 2-B, 10-D")).containsExactly("A", "B", "D");
    }

    @Test
    void mergeKeepsAllPages() throws IOException {
        var a = renderer.renderVariantPdf("A", 1, 2, questions(5), options(SheetTemplate.CLASSIC, false, false));
        var b = renderer.renderVariantPdf("B", 2, 2, questions(5), options(SheetTemplate.OLYMPIAD, false, false));
        byte[] merged = renderer.merge(List.of(a.pdfBytes(), b.pdfBytes()));
        assertThat(pages(merged)).isEqualTo(pages(a.pdfBytes()) + pages(b.pdfBytes()));
    }

    @Test
    void previewAndThumbnailsArePng() {
        var r = renderer.renderVariantPdf("A", 1, 2, questions(5), options(SheetTemplate.MODERN, false, true));
        var p = previews.preview(r, 5, 40);
        assertThat(p.page()).isEqualTo(1);
        assertThat(p.pageCount()).isEqualTo(2);
        assertThat(p.png()).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');
        for (SheetTemplate t : SheetTemplate.values()) {
            assertThat(previews.thumbnail(t)).hasSizeGreaterThan(1000);
        }
    }

    private static void dump(String name, byte[] pdf) throws IOException {
        Path dir = Path.of("target", "sheet-samples");
        Files.createDirectories(dir);
        Files.write(dir.resolve(name), pdf);
    }
}
