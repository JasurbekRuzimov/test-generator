package uz.testgenerator.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.stereotype.Service;
import uz.testgenerator.domain.SheetTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** PDF sahifasini PNG rasmga aylantiradi: generate sahifasidagi jonli ko'rinish va shablon rasmlari uchun. */
@Service
public class SheetPreviewService {

    public record Preview(byte[] png, int page, int pageCount, List<String> labels) {
        public String dataUrl() {
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
        }
    }

    private final PdfRenderService pdfRenderService;
    private final Map<SheetTemplate, byte[]> thumbnails = new ConcurrentHashMap<>();

    public SheetPreviewService(PdfRenderService pdfRenderService) {
        this.pdfRenderService = pdfRenderService;
    }

    /** @param page 0 dan boshlanadi; chegaradan chiqsa, oxirgi sahifa olinadi */
    public Preview preview(PdfRenderService.RenderResult render, int page, float dpi) {
        try (PDDocument doc = Loader.loadPDF(render.pdfBytes())) {
            int count = doc.getNumberOfPages();
            int p = Math.max(0, Math.min(page, count - 1));
            BufferedImage img = new PDFRenderer(doc).renderImageWithDPI(p, dpi, ImageType.RGB);
            return new Preview(png(img), p, count, render.pageLabels());
        } catch (IOException e) {
            throw new UncheckedIOException("Ko'rinishni chizib bo'lmadi", e);
        }
    }

    /** Shablon tanlash kartasidagi kichik rasm (namuna savollar bilan, bir marta chiziladi). */
    public byte[] thumbnail(SheetTemplate t) {
        return thumbnails.computeIfAbsent(t, key -> {
            SheetOptions d = SheetOptions.defaults(key);
            SheetOptions o = new SheetOptions(key, "Chilonzor tumani 145-maktab", "Matematika — nazorat ishi",
                "7-sinf", "D. Karimova", "40 daqiqa", d.fontSize(), d.columns(), d.optionLayout(), true,
                false, false, null, null);
            var render = pdfRenderService.renderVariantPdf("Matematika", 2, 4, SampleSheetData.questions(), o);
            return preview(render, 0, 46).png();
        });
    }

    private static byte[] png(BufferedImage img) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
