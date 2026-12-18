package uz.testgenerator.ai;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.PdfStamper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Yuklangan darslik faylini AI uchun tayyorlaydi: PDF'dan kerakli sahifalar, DOCX'dan matn, rasm o'zi. */
final class AiSourceFiles {

    private static final Pattern RANGE = Pattern.compile("^\\s*(\\d+)\\s*(?:[-–—]\\s*(\\d+))?\\s*$");
    /** API rasm cheklovi: 5 MB. */
    private static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;

    private AiSourceFiles() {}

    /** Fayldan olingan manba: yoki biriktirma (PDF/rasm), yoki matn (DOCX). */
    record Prepared(AiQuestionGenerator.Attachment attachment, String text, String label) {}

    static Prepared prepare(MultipartFile file, String pages, int maxPdfPages, int maxTextChars) throws IOException {
        String name = file.getOriginalFilename() == null ? "fayl" : file.getOriginalFilename();
        String lower = name.toLowerCase(Locale.ROOT);
        byte[] bytes = file.getBytes();

        if (lower.endsWith(".pdf")) {
            return preparePdf(bytes, name, pages, maxPdfPages);
        }
        if (lower.endsWith(".docx")) {
            String text = docxText(bytes);
            if (text.isBlank()) throw new AiGenerationException("Word faylida matn topilmadi.");
            if (text.length() > maxTextChars * 4) {
                throw new AiGenerationException("Word fayli juda katta. Kerakli bo'limni \"Matndan\" bo'limiga nusxa olib qo'ying.");
            }
            return new Prepared(null, text, name);
        }
        String mime = lower.endsWith(".png") ? "image/png"
            : lower.endsWith(".jpg") || lower.endsWith(".jpeg") ? "image/jpeg"
            : lower.endsWith(".webp") ? "image/webp" : null;
        if (mime != null) {
            if (bytes.length > MAX_IMAGE_BYTES) throw new AiGenerationException("Rasm 5 MB dan oshmasligi kerak.");
            return new Prepared(new AiQuestionGenerator.Attachment(bytes, mime), null, name);
        }
        throw new AiGenerationException("Faqat PDF, DOCX yoki rasm (JPG, PNG, WEBP) yuklash mumkin.");
    }

    private static Prepared preparePdf(byte[] bytes, String name, String pages, int maxPdfPages) throws IOException {
        PdfReader reader;
        try {
            reader = new PdfReader(bytes);
        } catch (Exception e) {
            throw new AiGenerationException("PDF faylni ochib bo'lmadi. U parol bilan himoyalangan yoki buzilgan bo'lishi mumkin.");
        }
        try {
            int total = reader.getNumberOfPages();
            int from = 1, to = total;
            if (pages != null && !pages.isBlank()) {
                Matcher m = RANGE.matcher(pages);
                if (!m.matches()) throw new AiGenerationException("Sahifalarni \"12-24\" yoki \"15\" ko'rinishida yozing.");
                from = Integer.parseInt(m.group(1));
                to = m.group(2) != null ? Integer.parseInt(m.group(2)) : from;
            }
            if (from < 1 || to < from || to > total) {
                throw new AiGenerationException("Faylda " + total + " bet bor. Sahifalarni shu oraliqda tanlang.");
            }
            if (to - from + 1 > maxPdfPages) {
                throw new AiGenerationException("Bir so'rovda " + maxPdfPages + " betgacha tanlash mumkin"
                    + (pages == null || pages.isBlank() ? " (faylda " + total + " bet bor). Sahifalarni kiriting, masalan 1-" + maxPdfPages + "." : "."));
            }
            if (from == 1 && to == total) {
                return new Prepared(new AiQuestionGenerator.Attachment(bytes, "application/pdf"), null, name);
            }
            reader.selectPages(from + "-" + to);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            PdfStamper stamper = new PdfStamper(reader, out);
            stamper.close();
            String label = name + " (" + (from == to ? from + "-bet" : from + "–" + to + "-betlar") + ")";
            return new Prepared(new AiQuestionGenerator.Attachment(out.toByteArray(), "application/pdf"), null, label);
        } catch (AiGenerationException e) {
            throw e;
        } catch (Exception e) {
            throw new AiGenerationException("PDF sahifalarini ajratib bo'lmadi: " + e.getMessage());
        } finally {
            reader.close();
        }
    }

    private static String docxText(byte[] bytes) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            for (XWPFParagraph p : doc.getParagraphs()) {
                String t = p.getText();
                if (t != null && !t.isBlank()) sb.append(t.strip()).append('\n');
            }
            for (XWPFTable table : doc.getTables()) {
                sb.append(table.getText()).append('\n');
            }
        } catch (Exception e) {
            throw new AiGenerationException("Word faylni o'qib bo'lmadi.");
        }
        return sb.toString().strip();
    }
}
