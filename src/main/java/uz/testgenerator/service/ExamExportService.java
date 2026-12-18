package uz.testgenerator.service;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import uz.testgenerator.domain.ExamEntity;
import uz.testgenerator.domain.FinishReason;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/** Imtihon natijalarini Excel'ga chiqarish: reyting, savollar tahlili, anti-cheating jurnali. */
@Service
public class ExamExportService {

    public byte[] export(ExamEntity exam, ExamService.LiveView view) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            CellStyle header = wb.createCellStyle();
            Font hf = wb.createFont();
            hf.setBold(true);
            hf.setColor(IndexedColors.WHITE.getIndex());
            header.setFont(hf);
            header.setFillForegroundColor(IndexedColors.INDIGO.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Sheet results = wb.createSheet("Natijalar");
            row(results, 0, null, "Imtihon: " + exam.getTitle() + " · kod " + exam.getCode());
            row(results, 2, header, "O'rin", "Ism", "To'g'ri", "Javob berilgan", "Savollar", "Foiz", "Qoidabuzarlik", "Holat", "Tugatgan vaqt");
            int r = 3;
            for (var x : view.ranking()) {
                row(results, r++, null, x.rank(), x.name(), x.correct(), x.answered(), x.total(), x.percent() + "%",
                    x.violations(), reason(x.finished(), x.finishReason()), x.finishedAt() == null ? "" : x.finishedAt());
            }
            widths(results, 7, 28, 9, 15, 10, 8, 14, 30, 14);

            Sheet questions = wb.createSheet("Savollar tahlili");
            row(questions, 0, header, "№", "Savol", "To'g'ri javob", "Javob berganlar", "To'g'ri javob berganlar", "Foiz", "A", "B", "C", "D");
            r = 1;
            for (var q : view.questions()) {
                List<Integer> c = q.optionCounts();
                row(questions, r++, null, q.no(), q.text(), q.correctOption(), q.answered(), q.correct(), q.percent() + "%",
                    c.get(0), c.get(1), c.get(2), c.get(3));
            }
            widths(questions, 6, 60, 14, 16, 22, 8, 6, 6, 6, 6);

            Sheet log = wb.createSheet("Anti-cheating");
            row(log, 0, header, "Vaqt", "Talaba", "Hodisa");
            r = 1;
            for (var a : view.alerts()) {
                row(log, r++, null, a.at(), a.name(),
                    "FULLSCREEN_EXIT".equals(a.type()) ? "To'liq ekrandan chiqdi" : "Boshqa oynaga o'tdi");
            }
            widths(log, 12, 28, 26);

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String reason(boolean finished, FinishReason reason) {
        if (!finished || reason == null) return "Yechmoqda";
        return switch (reason) {
            case SUBMITTED -> "Yakunladi";
            case TIME_UP -> "Vaqt tugadi";
            case VIOLATIONS -> "Avtomatik yakunlandi (qoidabuzarlik)";
            case CLOSED -> "O'qituvchi yakunladi";
        };
    }

    private static void row(Sheet sheet, int index, CellStyle style, Object... values) {
        Row row = sheet.createRow(index);
        for (int i = 0; i < values.length; i++) {
            Cell cell = row.createCell(i);
            if (values[i] instanceof Number n) cell.setCellValue(n.doubleValue());
            else cell.setCellValue(String.valueOf(values[i]));
            if (style != null) cell.setCellStyle(style);
        }
    }

    private static void widths(Sheet sheet, int... chars) {
        for (int i = 0; i < chars.length; i++) sheet.setColumnWidth(i, chars[i] * 256);
    }
}
