package uz.testgenerator.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.PageSize;
import com.lowagie.text.pdf.PdfContentByte;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.util.List;

import static uz.testgenerator.service.PdfRenderService.*;

/**
 * Doirachali javoblar varaqasi (OMR uslubida): burchak belgilari, ism/maktab, variant va
 * ishtirokchi ID doirachalari, har savol uchun A/B/C/D doirachalari.
 * Burchak belgilari keyinchalik varaqni kamera bilan avtomatik tekshirish uchun.
 */
@Component
public class AnswerSheetRenderer {

    /** @param optionCounts har bir savoldagi javob variantlari soni */
    public record Sheet(String heading, String subtitle, int variantNo, int totalVariants, List<Integer> optionCounts) {}

    private static final float BUBBLE_R = 5.6f;
    private static final float BUBBLE_STEP = 15.5f;
    private static final int ID_DIGITS = 5;

    public void draw(PdfContentByte cb, Document d, SheetFonts.Family f, Sheet s) {
        float pageW = PageSize.A4.getWidth(), pageH = PageSize.A4.getHeight();
        float left = 34, right = pageW - 34;

        // Burchak belgilari
        cb.saveState();
        cb.setColorFill(Color.BLACK);
        float m = 16, sq = 18;
        cb.rectangle(m, pageH - m - sq, sq, sq);
        cb.rectangle(pageW - m - sq, pageH - m - sq, sq, sq);
        cb.rectangle(m, m, sq, sq);
        cb.rectangle(pageW - m - sq, m, sq, sq);
        cb.fill();
        cb.restoreState();

        float y = pageH - 50;
        text(cb, "JAVOBLAR VARAQASI", f.heavy(), 16, INK, Element.ALIGN_CENTER, pageW / 2f, y);
        y -= 15;
        String sub = joinNonBlank(" · ", s.heading(), s.subtitle());
        text(cb, sub, f.regular(), fit(sub, f.regular(), 9, right - left - 60), MUTED, Element.ALIGN_CENTER, pageW / 2f, y);
        y -= 16;

        // --- Yuqori bloklar: ism | variant | ID
        float rowStep = 12.6f;
        float idW = ID_DIGITS * 15f + 22;
        float boxH = 24 + 18 + 10 * rowStep + 6;
        int variants = Math.max(Math.max(4, s.totalVariants()), s.variantNo());
        boolean variantBubbles = variants <= 10;
        float varW = 128;
        float gap = 12;
        float nameW = right - left - idW - varW - 2 * gap;

        // Ism bloki
        box(cb, left, y - boxH, nameW, boxH);
        String[] lines = {"FAMILIYA, ISM", "MAKTAB, SINF", "SANA", "O'QITUVCHI IMZOSI"};
        float ly = y - 14;
        for (String l : lines) {
            text(cb, l, f.bold(), 7, INK, Element.ALIGN_LEFT, left + 10, ly);
            line(cb, left + 10, ly - 20, left + nameW - 10, ly - 20, 0.7f);
            ly -= (boxH - 10) / lines.length;
        }

        // Variant bloki
        float vx = left + nameW + gap;
        box(cb, vx, y - boxH, varW, boxH);
        text(cb, "VARIANT", f.bold(), 7, INK, Element.ALIGN_LEFT, vx + 10, y - 14);
        text(cb, String.valueOf(s.variantNo()), f.heavy(), 30, INK, Element.ALIGN_CENTER, vx + varW / 2f, y - 52);
        if (variantBubbles) {
            text(cb, "Variant raqamini bo'yang:", f.regular(), 6.5f, MUTED, Element.ALIGN_LEFT, vx + 10, y - 72);
            float bx = vx + 10 + BUBBLE_R, by = y - 88;
            for (int v = 1; v <= variants; v++) {
                bubble(cb, f, bx, by, String.valueOf(v), 6f);
                bx += BUBBLE_STEP + 4;
                if (v % 5 == 0) {
                    bx = vx + 10 + BUBBLE_R;
                    by -= BUBBLE_STEP + 2;
                }
            }
        }

        // ID bloki
        float ix = right - idW;
        box(cb, ix, y - boxH, idW, boxH);
        text(cb, "ISHTIROKCHI ID", f.bold(), 7, INK, Element.ALIGN_LEFT, ix + 10, y - 14);
        for (int c = 0; c < ID_DIGITS; c++) {
            float cx = ix + 11 + c * 15f + BUBBLE_R + 1;
            cb.saveState();
            cb.setLineWidth(0.8f);
            cb.rectangle(cx - 6.5f, y - 38, 13, 15);
            cb.stroke();
            cb.restoreState();
            for (int digit = 0; digit < 10; digit++) {
                bubble(cb, f, cx, y - 50 - digit * rowStep, String.valueOf(digit), 5.2f);
            }
        }
        y -= boxH + 18;

        // Namuna
        text(cb, "Namuna:", f.bold(), 8, INK, Element.ALIGN_LEFT, left, y - 3);
        text(cb, "to'g'ri", f.regular(), 8, INK, Element.ALIGN_LEFT, left + 46, y - 3);
        filled(cb, left + 84, y);
        bubble(cb, f, left + 100, y, "B", 6f);
        text(cb, "noto'g'ri", f.regular(), 8, INK, Element.ALIGN_LEFT, left + 124, y - 3);
        bubble(cb, f, left + 170, y, "✓", 7f);
        bubble(cb, f, left + 186, y, "×", 8f);
        text(cb, "— qora yoki ko'k ruchka bilan doirachani to'liq bo'yang", f.regular(), 8, MUTED,
            Element.ALIGN_LEFT, left + 200, y - 3);
        y -= 16;

        // --- Javoblar jadvali
        List<Integer> counts = s.optionCounts();
        int n = counts.size();
        int maxOpts = Math.max(2, counts.stream().mapToInt(Integer::intValue).max().orElse(4));
        float footerY = 52;
        float gridTop = y, gridBottom = footerY + 18;
        float innerW = right - left - 24;
        float colW = 30 + maxOpts * BUBBLE_STEP + 18;
        int colsFit = Math.max(1, Math.min(5, (int) (innerW / colW)));
        int cols = Math.max(1, Math.min(colsFit, (int) Math.ceil(n / 15.0)));
        int rows = (int) Math.ceil(n / (double) cols);
        float availH = gridTop - gridBottom - 18;
        float pitch = Math.min(19f, availH / Math.max(rows, 1));
        if (pitch < 13f) {
            // Juda ko'p savol: ustunlar sonini oshiramiz
            cols = colsFit;
            rows = (int) Math.ceil(n / (double) cols);
            pitch = Math.max(11.5f, Math.min(19f, availH / Math.max(rows, 1)));
        }
        float gridH = rows * pitch + 16;
        box(cb, left, gridTop - gridH, right - left, gridH);
        float colStep = innerW / cols;
        for (int i = 0; i < n; i++) {
            int col = i / rows, row = i % rows;
            float cx = left + 12 + col * colStep;
            float cy = gridTop - 8 - pitch / 2f - row * pitch;
            if (cy < gridBottom) break;
            text(cb, String.valueOf(i + 1), f.bold(), 9, INK, Element.ALIGN_RIGHT, cx + 22, cy - 3.2f);
            for (int o = 0; o < counts.get(i); o++) {
                bubble(cb, f, cx + 32 + BUBBLE_R + o * BUBBLE_STEP, cy, String.valueOf(letter(o)), 6f);
            }
        }

        text(cb, "Tekshiruvchi: ________________      Ball: ________", f.regular(), 8.5f, INK,
            Element.ALIGN_LEFT, left, footerY);
        text(cb, "Variant " + s.variantNo() + " · Examaker", f.regular(), 8, MUTED, Element.ALIGN_RIGHT, right, footerY);
    }

    private static void box(PdfContentByte cb, float x, float y, float w, float h) {
        cb.saveState();
        cb.setColorStroke(INK);
        cb.setLineWidth(1.1f);
        cb.rectangle(x, y, w, h);
        cb.stroke();
        cb.restoreState();
    }

    private static void line(PdfContentByte cb, float x1, float y1, float x2, float y2, float w) {
        cb.saveState();
        cb.setColorStroke(INK);
        cb.setLineWidth(w);
        cb.moveTo(x1, y1);
        cb.lineTo(x2, y2);
        cb.stroke();
        cb.restoreState();
    }

    private static void bubble(PdfContentByte cb, SheetFonts.Family f, float cx, float cy, String label, float size) {
        cb.saveState();
        cb.setColorStroke(INK);
        cb.setLineWidth(0.75f);
        cb.circle(cx, cy, BUBBLE_R);
        cb.stroke();
        cb.restoreState();
        text(cb, label, f.regular(), size, new Color(0x44, 0x44, 0x44), Element.ALIGN_CENTER, cx, cy - size * 0.36f);
    }

    private static void filled(PdfContentByte cb, float cx, float cy) {
        cb.saveState();
        cb.setColorFill(INK);
        cb.circle(cx, cy, BUBBLE_R);
        cb.fill();
        cb.restoreState();
    }
}
