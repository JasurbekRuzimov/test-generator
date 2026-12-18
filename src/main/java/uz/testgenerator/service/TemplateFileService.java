package uz.testgenerator.service;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * Import uchun yuklab olinadigan Word va Excel shablonlar. Fayllar namuna savollar bilan
 * to'ldirilgan va importer aynan shu formatni o'qiydi (testlar buni tekshiradi).
 */
@Service
public class TemplateFileService {

    public record Sample(String question, List<String> options, char answer) {}

    public static final List<Sample> SAMPLES = List.of(
        new Sample("O'zbekiston poytaxti qaysi shahar?", List.of("Samarqand", "Toshkent", "Buxoro", "Xiva"), 'B'),
        new Sample("7 × 8 nechaga teng?", List.of("54", "56", "64", "48"), 'B'),
        new Sample("H₂O bu ...", List.of("Tuz", "Suv", "Kislota", "Gaz"), 'B'),
        new Sample("Yer Quyosh atrofini necha kunda aylanib chiqadi?", List.of("30", "180", "365", "730"), 'C'),
        new Sample("Eng katta okean qaysi?", List.of("Atlantika", "Hind", "Shimoliy Muz", "Tinch"), 'D')
    );

    private final byte[] docx;
    private final byte[] xlsx;

    public TemplateFileService() {
        this.docx = buildDocx();
        this.xlsx = buildXlsx();
    }

    public byte[] docx() { return docx.clone(); }
    public byte[] xlsx() { return xlsx.clone(); }

    private static byte[] buildDocx() {
        try (XWPFDocument doc = new XWPFDocument(); var out = new ByteArrayOutputStream()) {
            XWPFParagraph title = doc.createParagraph();
            title.setAlignment(ParagraphAlignment.LEFT);
            XWPFRun t = title.createRun();
            t.setText("Examaker: test shabloni");
            t.setBold(true);
            t.setFontSize(16);

            for (String line : List.of(
                "Har bir savol \"Q:\" bilan boshlanadi, keyin 4 ta variant (A, B, C, D) va \"ANS:\" qatorida to'g'ri javob harfi.",
                "Savollar orasiga \"---\" qo'ying. Namuna savollarni o'chirib, o'zingiznikini yozing.",
                "Bu izoh qatorlari importda hisobga olinmaydi.")) {
                XWPFRun r = doc.createParagraph().createRun();
                r.setText(line);
                r.setItalic(true);
                r.setColor("64748B");
                r.setFontSize(10);
            }
            doc.createParagraph().createRun().setText("---");

            for (Sample s : SAMPLES) {
                XWPFRun q = doc.createParagraph().createRun();
                q.setBold(true);
                q.setText("Q: " + s.question());
                for (int i = 0; i < 4; i++) {
                    doc.createParagraph().createRun().setText((char) ('A' + i) + ") " + s.options().get(i));
                }
                XWPFRun ans = doc.createParagraph().createRun();
                ans.setBold(true);
                ans.setColor("16A34A");
                ans.setText("ANS: " + s.answer());
                doc.createParagraph().createRun().setText("---");
            }
            doc.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] buildXlsx() {
        try (XSSFWorkbook wb = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Savollar");

            CellStyle header = wb.createCellStyle();
            Font hf = wb.createFont();
            hf.setBold(true);
            hf.setColor(IndexedColors.WHITE.getIndex());
            header.setFont(hf);
            header.setFillForegroundColor(IndexedColors.SEA_GREEN.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            header.setVerticalAlignment(VerticalAlignment.CENTER);

            CellStyle wrap = wb.createCellStyle();
            wrap.setWrapText(true);
            wrap.setVerticalAlignment(VerticalAlignment.TOP);

            CellStyle answer = wb.createCellStyle();
            Font af = wb.createFont();
            af.setBold(true);
            af.setColor(IndexedColors.GREEN.getIndex());
            answer.setFont(af);
            answer.setAlignment(HorizontalAlignment.CENTER);
            answer.setVerticalAlignment(VerticalAlignment.TOP);

            String[] titles = {"Savol", "A variant", "B variant", "C variant", "D variant", "Javob"};
            Row h = sheet.createRow(0);
            h.setHeightInPoints(22);
            for (int i = 0; i < titles.length; i++) {
                Cell c = h.createCell(i);
                c.setCellValue(titles[i]);
                c.setCellStyle(header);
            }

            int r = 1;
            for (Sample s : SAMPLES) {
                Row row = sheet.createRow(r++);
                Cell q = row.createCell(0);
                q.setCellValue(s.question());
                q.setCellStyle(wrap);
                for (int i = 0; i < 4; i++) {
                    Cell c = row.createCell(i + 1);
                    c.setCellValue(s.options().get(i));
                    c.setCellStyle(wrap);
                }
                Cell a = row.createCell(5);
                a.setCellValue(String.valueOf(s.answer()));
                a.setCellStyle(answer);
            }

            sheet.setColumnWidth(0, 50 * 256);
            for (int i = 1; i <= 4; i++) sheet.setColumnWidth(i, 18 * 256);
            sheet.setColumnWidth(5, 9 * 256);
            sheet.createFreezePane(0, 1);

            // "Javob" ustunida faqat A/B/C/D tanlanadi
            DataValidationHelper dv = sheet.getDataValidationHelper();
            DataValidation validation = dv.createValidation(
                dv.createExplicitListConstraint(new String[]{"A", "B", "C", "D"}),
                new CellRangeAddressList(1, 1000, 5, 5));
            validation.setShowErrorBox(true);
            validation.createErrorBox("Javob", "Faqat A, B, C yoki D tanlang.");
            sheet.addValidationData(validation);

            Sheet help = wb.createSheet("Yo'riqnoma");
            String[] lines = {
                "Examaker: Excel shablon",
                "1. \"Savollar\" varag'ida har bir savol alohida qatorda.",
                "2. A–D ustunlariga javob variantlarini yozing.",
                "3. \"Javob\" ustunida to'g'ri javob harfini tanlang (A, B, C yoki D).",
                "4. Namuna qatorlarni o'chirib, o'zingiznikini yozing va faylni Examaker'da import qiling.",
                "Importda faqat birinchi varaq o'qiladi."
            };
            for (int i = 0; i < lines.length; i++) help.createRow(i).createCell(0).setCellValue(lines[i]);
            help.setColumnWidth(0, 90 * 256);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
