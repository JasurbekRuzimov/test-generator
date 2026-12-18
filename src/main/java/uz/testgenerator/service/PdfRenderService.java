package uz.testgenerator.service;

import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import org.springframework.stereotype.Service;
import uz.testgenerator.domain.OptionEntity;
import uz.testgenerator.domain.QuestionEntity;
import uz.testgenerator.domain.SheetTemplate;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.*;
import java.util.List;

/**
 * Test variantini tanlangan varaq shablonida PDF qilib chizadi (OpenPDF).
 * Har shablonning o'z sarlavhasi va pastki yozuvi bor; savollar 1 yoki 2 ustunda oqadi,
 * kerak bo'lsa oxiriga doirachali javoblar varaqasi va javob kaliti qo'shiladi.
 */
@Service
public class PdfRenderService {

    static final Color INK = new Color(0x11, 0x11, 0x11);
    static final Color MUTED = new Color(0x6b, 0x65, 0x85);
    static final Color LINE = new Color(0xd8, 0xd2, 0xf3);
    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private final SheetFonts fonts;
    private final AnswerSheetRenderer answerSheetRenderer;

    public PdfRenderService(SheetFonts fonts, AnswerSheetRenderer answerSheetRenderer) {
        this.fonts = fonts;
        this.answerSheetRenderer = answerSheetRenderer;
    }

    /** Chop etiladigan savol: variantlar aralashtirilgandan keyingi tartibda. */
    public record SheetQuestion(String text, List<String> options, int correctIndex) {
        public char correctLetter() {
            return letter(correctIndex);
        }
    }

    /**
     * @param pageLabels jonli ko'rinishdagi sahifa nomlari ("1-sahifa", "Javoblar varaqasi", ...)
     */
    public record RenderResult(byte[] pdfBytes, String answerKeyText, List<String> pageLabels) {}

    /** Savollarni varaq uchun tayyorlaydi; kerak bo'lsa javob variantlarini aralashtiradi. */
    public static List<SheetQuestion> prepare(List<QuestionEntity> questions, boolean shuffleOptions, Random random) {
        List<SheetQuestion> out = new ArrayList<>(questions.size());
        for (QuestionEntity q : questions) {
            List<OptionEntity> opts = new ArrayList<>(q.getOptions());
            if (shuffleOptions) {
                for (int j = opts.size() - 1; j > 0; j--) {
                    int k = random.nextInt(j + 1);
                    OptionEntity tmp = opts.get(j);
                    opts.set(j, opts.get(k));
                    opts.set(k, tmp);
                }
            }
            int correct = 0;
            for (int pos = 0; pos < opts.size(); pos++) {
                if (opts.get(pos).getOriginalIndex() == q.getCorrectIndex()) {
                    correct = pos;
                    break;
                }
            }
            out.add(new SheetQuestion(safe(q.getText()), opts.stream().map(o -> safe(o.getText())).toList(), correct));
        }
        return out;
    }

    /** "1-A, 2-B, ..." ko'rinishidagi javob kaliti. */
    public static String answerKeyText(List<SheetQuestion> questions) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < questions.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(i + 1).append('-').append(questions.get(i).correctLetter());
        }
        return sb.toString();
    }

    public RenderResult renderVariantPdf(String testTitle, int variantNo, int totalVariants,
                                         List<SheetQuestion> questions, SheetOptions o) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Layout layout = Layout.of(o.template());
            Document document = new Document(PageSize.A4, layout.side, layout.side, layout.top, layout.bottom);
            PdfWriter writer = PdfWriter.getInstance(document, baos);
            SheetFonts.Family f = fonts.forTemplate(o.template());
            String title = firstNonBlank(o.title(), testTitle);

            FooterEvent footer = new FooterEvent(o, f, questions.size());
            writer.setPageEvent(footer);
            document.open();

            List<String> labels = new ArrayList<>();
            ColumnText flow = new ColumnText(writer.getDirectContent());
            for (int i = 0; i < questions.size(); i++) {
                flow.addElement(questionBlock(i + 1, questions.get(i), o, f));
            }

            boolean firstPage = true;
            while (true) {
                float top = firstPage
                    ? drawHeader(writer.getDirectContent(), document, o, f, title, variantNo)
                    : continuationTop(writer.getDirectContent(), document, o);
                firstPage = false;
                labels.add((labels.size() + 1) + "-sahifa");
                int status = layoutColumns(writer.getDirectContent(), flow, document, top, o);
                if (!ColumnText.hasMoreText(status)) break;
                document.newPage();
            }

            String key = answerKeyText(questions);

            if (o.hasAnswerSheet()) {
                document.newPage();
                footer.kind = PageKind.ANSWER_SHEET;
                answerSheetRenderer.draw(writer.getDirectContent(), document, fonts.inter(),
                    new AnswerSheetRenderer.Sheet(firstNonBlank(o.schoolName(), title),
                        joinNonBlank(" · ", o.schoolName() == null ? null : title, o.className()),
                        variantNo, totalVariants, questions.stream().map(q -> q.options().size()).toList()));
                labels.add("Javoblar varaqasi");
            }

            if (o.keyInVariant()) {
                document.newPage();
                footer.kind = PageKind.KEY;
                addKeyTable(document, title, new TreeMap<>(Map.of(variantNo, key)));
                labels.add("Javob kaliti");
            }

            document.close();
            return new RenderResult(baos.toByteArray(), key, labels);
        } catch (DocumentException e) {
            throw new IllegalStateException("PDF yaratishda xatolik: " + e.getMessage(), e);
        }
    }

    /** Barcha variantlarning javob kaliti bitta PDF'da (faqat o'qituvchi uchun). */
    public byte[] renderAnswerKeyPdf(String title, Map<Integer, String> keysByVariant) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Document document = new Document(PageSize.A4, 44, 44, 48, 48);
            PdfWriter.getInstance(document, baos);
            document.open();
            addKeyTable(document, title, new TreeMap<>(keysByVariant));
            document.close();
            return baos.toByteArray();
        } catch (DocumentException e) {
            throw new IllegalStateException("PDF yaratishda xatolik: " + e.getMessage(), e);
        }
    }

    /** Bir nechta PDF'ni ketma-ket bitta faylga birlashtiradi (hamma variantni bir yo'la chop etish uchun). */
    public byte[] merge(List<byte[]> pdfs) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Document document = new Document();
            PdfCopy copy = new PdfCopy(document, baos);
            document.open();
            for (byte[] pdf : pdfs) {
                PdfReader reader = new PdfReader(pdf);
                for (int p = 1; p <= reader.getNumberOfPages(); p++) {
                    copy.addPage(copy.getImportedPage(reader, p));
                }
                copy.freeReader(reader);
                reader.close();
            }
            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("PDF'larni birlashtirishda xatolik: " + e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------------ layout

    private record Layout(float side, float top, float bottom) {
        static Layout of(SheetTemplate t) {
            return switch (t) {
                case CLASSIC -> new Layout(50, 46, 54);
                case COMPACT -> new Layout(30, 28, 40);
                case MODERN -> new Layout(40, 40, 50);
                case OLYMPIAD -> new Layout(38, 34, 44);
            };
        }
    }

    private int layoutColumns(PdfContentByte cb, ColumnText flow, Document d, float top, SheetOptions o)
        throws DocumentException {
        float left = d.left();
        float right = d.right();
        float bottom = d.bottom();
        if (o.columns() == 1) {
            flow.setSimpleColumn(left, bottom, right, top);
            return flow.go();
        }
        float gutter = o.template() == SheetTemplate.COMPACT ? 20f : 24f;
        float colWidth = (right - left - gutter) / 2f;
        flow.setSimpleColumn(left, bottom, left + colWidth, top);
        int status = flow.go();
        if (ColumnText.hasMoreText(status)) {
            float leftEnd = flow.getYLine();
            flow.setSimpleColumn(left + colWidth + gutter, bottom, right, top);
            status = flow.go();
            if (o.template() == SheetTemplate.COMPACT || o.template() == SheetTemplate.OLYMPIAD) {
                float x = left + colWidth + gutter / 2f;
                cb.saveState();
                cb.setColorStroke(new Color(0x99, 0x99, 0x99));
                cb.setLineWidth(0.5f);
                cb.moveTo(x, top);
                cb.lineTo(x, Math.min(leftEnd, flow.getYLine()) + 4);
                cb.stroke();
                cb.restoreState();
            }
        }
        return status;
    }

    // ------------------------------------------------------------------ question block

    private PdfPTable questionBlock(int no, SheetQuestion q, SheetOptions o, SheetFonts.Family f) {
        float fs = o.fontSize();
        boolean modern = o.template() == SheetTemplate.MODERN;
        float gap = switch (o.template()) {
            case CLASSIC -> fs * 0.85f;
            case COMPACT -> fs * 0.5f;
            default -> fs * 0.7f;
        };

        PdfPTable outer;
        PdfPCell body = cell();
        body.setPaddingBottom(gap);

        if (modern) {
            outer = new PdfPTable(2);
            try {
                outer.setWidths(new float[]{fs * 2.1f, o.columns() == 1 ? 500f : 240f});
            } catch (DocumentException ignored) {
                // o'lchamlar musbat
            }
            PdfPCell numCell = cell();
            numCell.setCellEvent(new NumberBadge(no, f.bold(), fs * 0.78f, o.accent()));
            numCell.setMinimumHeight(fs * 1.7f);
            outer.addCell(numCell);

            Paragraph text = new Paragraph(q.text(), font(f.medium(), fs, INK));
            text.setLeading(fs * 1.3f);
            body.addElement(text);
            body.addElement(optionsTable(q, o, f, fs - 1f, 0f));
        } else {
            outer = new PdfPTable(1);
            Paragraph text = new Paragraph();
            text.add(new Chunk(no + ". ", font(f.bold(), fs, INK)));
            text.add(new Chunk(q.text(), font(f.regular(), fs, INK)));
            text.setLeading(fs * 1.25f);
            body.addElement(text);
            body.addElement(optionsTable(q, o, f, fs, o.template() == SheetTemplate.CLASSIC ? fs * 1.4f : fs * 1.1f));
        }
        outer.addCell(body);
        outer.setWidthPercentage(100);
        outer.setSplitLate(true);
        outer.setKeepTogether(true);
        return outer;
    }

    private PdfPTable optionsTable(SheetQuestion q, SheetOptions o, SheetFonts.Family f, float fs, float indent) {
        int n = Math.max(1, q.options().size());
        int cols = Math.min(o.optionLayout().getPerRow(), n);
        boolean modern = o.template() == SheetTemplate.MODERN;
        PdfPTable t = new PdfPTable(cols);
        t.setWidthPercentage(100);
        for (int i = 0; i < q.options().size(); i++) {
            Phrase p = new Phrase();
            if (modern) {
                p.add(new Chunk(letter(i) + "  ", font(f.bold(), fs, o.accent())));
            } else {
                p.add(new Chunk(letter(i) + ") ", font(f.regular(), fs, INK)));
            }
            p.add(new Chunk(q.options().get(i), font(f.regular(), fs, modern ? new Color(0x33, 0x33, 0x33) : INK)));
            PdfPCell c = cell();
            c.setPhrase(p);
            c.setLeading(0, 1.2f);
            c.setPaddingTop(fs * 0.1f);
            c.setPaddingRight(fs * 0.4f);
            c.setPaddingLeft(i % cols == 0 ? indent : 0f);
            t.addCell(c);
        }
        int rest = q.options().size() % cols;
        if (rest != 0) {
            for (int i = rest; i < cols; i++) t.addCell(cell());
        }
        PdfPCell wrap = cell();
        wrap.addElement(t);
        PdfPTable holder = new PdfPTable(1);
        holder.setWidthPercentage(100);
        holder.addCell(wrap);
        holder.setSpacingBefore(fs * 0.15f);
        return holder;
    }

    /** Zamonaviy shablondagi savol raqami: och fonli doiracha. */
    private record NumberBadge(int no, BaseFont bf, float size, Color accent) implements PdfPCellEvent {
        @Override
        public void cellLayout(PdfPCell cell, Rectangle pos, PdfContentByte[] canvases) {
            float r = size * 1.05f;
            float cx = pos.getLeft() + r;
            float cy = pos.getTop() - r - 0.5f;
            PdfContentByte bg = canvases[PdfPTable.BACKGROUNDCANVAS];
            bg.saveState();
            bg.setColorFill(tint(accent, 0.88f));
            bg.circle(cx, cy, r);
            bg.fill();
            bg.restoreState();
            ColumnText.showTextAligned(canvases[PdfPTable.TEXTCANVAS], Element.ALIGN_CENTER,
                new Phrase(String.valueOf(no), new Font(bf, no > 99 ? size * 0.8f : size, Font.NORMAL, accent)),
                cx, cy - size * 0.36f, 0);
        }
    }

    // ------------------------------------------------------------------ headers

    private float drawHeader(PdfContentByte cb, Document d, SheetOptions o, SheetFonts.Family f, String title, int variantNo)
        throws DocumentException {
        return switch (o.template()) {
            case CLASSIC -> classicHeader(cb, d, o, f, title, variantNo);
            case COMPACT -> compactHeader(cb, d, o, f, title, variantNo);
            case MODERN -> modernHeader(cb, d, o, f, title, variantNo);
            case OLYMPIAD -> olympiadHeader(cb, d, o, f, title, variantNo);
        };
    }

    private float continuationTop(PdfContentByte cb, Document d, SheetOptions o) {
        if (o.template() == SheetTemplate.MODERN) {
            cb.saveState();
            cb.setColorFill(o.accent());
            cb.rectangle(0, PageSize.A4.getHeight() - 8, PageSize.A4.getWidth(), 8);
            cb.fill();
            cb.restoreState();
        }
        return d.top();
    }

    private float classicHeader(PdfContentByte cb, Document d, SheetOptions o, SheetFonts.Family f, String title, int variantNo) {
        float fs = o.fontSize();
        float left = d.left(), right = d.right(), cx = (left + right) / 2f, width = right - left;
        float y = d.top() - fs;
        if (notBlank(o.schoolName())) {
            String s = o.schoolName().toUpperCase(Locale.ROOT);
            text(cb, s, f.regular(), fit(s, f.regular(), fs - 1, width), INK, Element.ALIGN_CENTER, cx, y);
            y -= fs * 1.7f;
        }
        float ts = fit(title, f.bold(), fs + 4, width);
        text(cb, title, f.bold(), ts, INK, Element.ALIGN_CENTER, cx, y - 2);
        y -= ts * 1.35f;
        String sub = joinNonBlank(" · ", o.className(), o.duration());
        if (notBlank(sub)) {
            text(cb, sub, f.italic(), fs - 1, INK, Element.ALIGN_CENTER, cx, y);
            y -= fs * 1.3f;
        }
        y -= fs * 1.2f;
        Phrase variant = new Phrase();
        variant.add(new Chunk("Variant: ", font(f.regular(), fs - 0.5f, INK)));
        variant.add(new Chunk(String.valueOf(variantNo), font(f.bold(), fs - 0.5f, INK)));
        ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT, variant, right, y, 0);
        if (o.studentFields()) {
            text(cb, "F.I.Sh.: ______________________________", f.regular(), fs - 0.5f, INK, Element.ALIGN_LEFT, left, y);
            y -= fs * 1.6f;
            text(cb, "Sinf: __________     Sana: ____/____/______", f.regular(), fs - 0.5f, INK, Element.ALIGN_LEFT, left, y);
            text(cb, "Baho: ________", f.regular(), fs - 0.5f, INK, Element.ALIGN_RIGHT, right, y);
        }
        y -= fs * 0.9f;
        cb.saveState();
        cb.setColorStroke(INK);
        cb.setLineWidth(1.2f);
        cb.moveTo(left, y);
        cb.lineTo(right, y);
        cb.stroke();
        cb.setLineWidth(0.4f);
        cb.moveTo(left, y - 2.5f);
        cb.lineTo(right, y - 2.5f);
        cb.stroke();
        cb.restoreState();
        return y - fs * 1.1f;
    }

    private float compactHeader(PdfContentByte cb, Document d, SheetOptions o, SheetFonts.Family f, String title, int variantNo) {
        float fs = o.fontSize();
        float left = d.left(), right = d.right();
        float y = d.top() - fs - 2;

        String variant = "Variant " + variantNo;
        float vw = f.bold().getWidthPoint(variant, fs);
        text(cb, variant, f.bold(), fs, INK, Element.ALIGN_RIGHT, right, y);
        float rightBlock = vw;
        if (notBlank(o.schoolName())) {
            String school = o.schoolName() + "  ·  ";
            float ss = fit(school, f.regular(), fs - 0.5f, (right - left) * 0.4f);
            text(cb, school, f.regular(), ss, INK, Element.ALIGN_RIGHT, right - vw, y);
            rightBlock += f.regular().getWidthPoint(school, ss);
        }
        String head = joinNonBlank(" · ", title, o.className(), o.duration());
        float hs = fit(head, f.bold(), fs + 2.5f, right - left - rightBlock - 12);
        text(cb, head, f.bold(), hs, INK, Element.ALIGN_LEFT, left, y);
        y -= fs * 0.6f;
        cb.saveState();
        cb.setLineWidth(0.8f);
        cb.setColorStroke(INK);
        cb.moveTo(left, y);
        cb.lineTo(right, y);
        cb.stroke();
        cb.restoreState();
        y -= fs * 1.35f;
        if (o.studentFields()) {
            text(cb, "F.I.Sh.: ________________________________     Sinf: __________     Sana: ____________",
                f.regular(), fs - 0.5f, INK, Element.ALIGN_LEFT, left, y);
            y -= fs * 0.9f;
        }
        return y - 4;
    }

    private float modernHeader(PdfContentByte cb, Document d, SheetOptions o, SheetFonts.Family f, String title, int variantNo)
        throws DocumentException {
        float fs = o.fontSize();
        float pageW = PageSize.A4.getWidth(), pageH = PageSize.A4.getHeight();
        float left = d.left(), right = d.right();
        Color accent = o.accent();
        float bandH = 96;
        float cy = pageH - bandH / 2f;

        cb.saveState();
        cb.setColorFill(accent);
        cb.rectangle(0, pageH - bandH, pageW, bandH);
        cb.fill();
        cb.restoreState();

        float x = left;
        if (o.hasLogo()) {
            float r = 29;
            float lx = left + r;
            cb.saveState();
            cb.setColorFill(Color.WHITE);
            cb.setColorStroke(tint(accent, 0.6f));
            cb.setLineWidth(2f);
            cb.circle(lx, cy, r);
            cb.fillStroke();
            cb.restoreState();
            try {
                Image img = Image.getInstance(o.logo());
                img.scaleToFit(r * 1.45f, r * 1.45f);
                img.setAbsolutePosition(lx - img.getScaledWidth() / 2f, cy - img.getScaledHeight() / 2f);
                cb.saveState();
                cb.circle(lx, cy, r - 2);
                cb.clip();
                cb.newPath();
                cb.addImage(img);
                cb.restoreState();
            } catch (Exception ignored) {
                // Buzilgan logo: varaq logosiz chiqadi
            }
            x = left + 2 * r + 16;
        }

        float badgeW = 64, badgeH = 54;
        float bx = right - badgeW;
        cb.saveState();
        cb.setColorFill(Color.WHITE);
        cb.roundRectangle(bx, cy - badgeH / 2f, badgeW, badgeH, 10);
        cb.fill();
        cb.restoreState();
        text(cb, "VARIANT", f.bold(), 7, accent, Element.ALIGN_CENTER, bx + badgeW / 2f, cy + 11);
        text(cb, String.valueOf(variantNo), f.heavy(), variantNo > 99 ? 17 : 23, accent, Element.ALIGN_CENTER,
            bx + badgeW / 2f, cy - 16);

        float textW = bx - x - 14;
        Color soft = new Color(255, 255, 255, 220);
        String sub = joinNonBlank(" · ", o.className(), notBlank(o.teacher()) ? "O'qituvchi: " + o.teacher() : null);
        float ty = cy + (notBlank(sub) ? 0 : -6);
        if (notBlank(o.schoolName())) {
            String s = o.schoolName().toUpperCase(Locale.ROOT);
            text(cb, s, f.medium(), fit(s, f.medium(), 8, textW), soft, Element.ALIGN_LEFT, x, ty + 17);
        } else {
            ty += 6;
        }
        text(cb, title, f.heavy(), fit(title, f.heavy(), 17, textW), Color.WHITE, Element.ALIGN_LEFT, x, ty - 3);
        if (notBlank(sub)) {
            text(cb, sub, f.regular(), fit(sub, f.regular(), 9, textW), soft, Element.ALIGN_LEFT, x, ty - 19);
        }

        float y = pageH - bandH - 16;
        if (o.studentFields()) {
            float gap = 10, h = 30;
            float unit = (right - left - 2 * gap) / 4f;
            float[] widths = {unit * 2, unit, unit};
            String[] labels = {"FAMILIYA, ISM", "SINF", "SANA"};
            float bxx = left;
            for (int i = 0; i < 3; i++) {
                cb.saveState();
                cb.setColorStroke(tint(accent, 0.75f));
                cb.setLineWidth(0.8f);
                cb.roundRectangle(bxx, y - h, widths[i], h, 6);
                cb.stroke();
                cb.restoreState();
                text(cb, labels[i], f.bold(), 6.5f, MUTED, Element.ALIGN_LEFT, bxx + 8, y - 10);
                bxx += widths[i] + gap;
            }
            y -= h + 14;
        }
        return y;
    }

    private float olympiadHeader(PdfContentByte cb, Document d, SheetOptions o, SheetFonts.Family f, String title, int variantNo) {
        float fs = o.fontSize();
        float left = d.left(), right = d.right();
        float top = d.top();
        float h = 48;
        cb.saveState();
        cb.setColorStroke(INK);
        cb.setLineWidth(1.3f);
        cb.rectangle(left, top - h, right - left, h);
        cb.stroke();
        cb.restoreState();

        String variant = "VARIANT " + variantNo;
        float vw = f.heavy().getWidthPoint(variant, 12) + 22;
        float vx = right - 10 - vw;
        cb.saveState();
        cb.setLineWidth(1.3f);
        cb.rectangle(vx, top - h / 2f - 12, vw, 24);
        cb.stroke();
        cb.restoreState();
        text(cb, variant, f.heavy(), 12, INK, Element.ALIGN_CENTER, vx + vw / 2f, top - h / 2f - 4.5f);

        float textW = vx - left - 24;
        if (notBlank(o.schoolName())) {
            String s = o.schoolName().toUpperCase(Locale.ROOT);
            text(cb, s, f.bold(), fit(s, f.bold(), 7.5f, textW), INK, Element.ALIGN_LEFT, left + 12, top - 17);
        }
        String head = joinNonBlank(" · ", title, o.className());
        float hy = notBlank(o.schoolName()) ? top - 36 : top - h / 2f - 5;
        text(cb, head, f.heavy(), fit(head, f.heavy(), 14, textW), INK, Element.ALIGN_LEFT, left + 12, hy);

        float y = top - h - 14;
        String instr = "Javoblarni faqat javoblar varaqasiga belgilang: doirachani to'liq bo'yang. "
            + "Savollar varaqasiga yozilgan javoblar hisobga olinmaydi.";
        if (notBlank(o.duration())) instr += " Vaqt: " + o.duration() + ".";
        ColumnText ct = new ColumnText(cb);
        ct.setSimpleColumn(left, y - 30, right, y + 8);
        Paragraph p = new Paragraph(instr, font(f.regular(), Math.max(7.5f, fs - 2), new Color(0x33, 0x33, 0x33)));
        p.setLeading(Math.max(7.5f, fs - 2) * 1.3f);
        ct.addElement(p);
        try {
            ct.go();
        } catch (DocumentException ignored) {
            // ko'rsatma qisqa, sig'adi
        }
        return ct.getYLine() - 10;
    }

    // ------------------------------------------------------------------ footer

    enum PageKind { QUESTIONS, ANSWER_SHEET, KEY }

    private static final class FooterEvent extends PdfPageEventHelper {
        private final SheetOptions o;
        private final SheetFonts.Family f;
        private final int questionCount;
        private PdfTemplate total;
        PageKind kind = PageKind.QUESTIONS;

        FooterEvent(SheetOptions o, SheetFonts.Family f, int questionCount) {
            this.o = o;
            this.f = f;
            this.questionCount = questionCount;
        }

        @Override
        public void onOpenDocument(PdfWriter writer, Document document) {
            total = writer.getDirectContent().createTemplate(30, 12);
        }

        @Override
        public void onEndPage(PdfWriter writer, Document d) {
            if (kind == PageKind.ANSWER_SHEET) return;
            PdfContentByte cb = writer.getDirectContent();
            int page = writer.getPageNumber();
            float size = 8;
            Color gray = new Color(0x77, 0x77, 0x77);
            float left = d.left(), right = d.right();
            float y = d.bottom() - (o.template() == SheetTemplate.COMPACT ? 22 : 26);
            BaseFont bf = f.regular();

            String leftText;
            String pagePrefix;
            switch (o.template()) {
                case CLASSIC -> {
                    String prefix = joinNonBlank("   ·   ", notBlank(o.teacher()) ? "O'qituvchi: " + o.teacher() : null,
                        page + "-sahifa / ");
                    float w = bf.getWidthPoint(prefix, size + 1) + bf.getWidthPoint("99", size + 1);
                    float x = (left + right) / 2f - w / 2f;
                    text(cb, prefix, bf, size + 1, gray, Element.ALIGN_LEFT, x, y);
                    cb.addTemplate(total, x + bf.getWidthPoint(prefix, size + 1), y);
                    return;
                }
                case COMPACT -> {
                    leftText = joinNonBlank(" · ", questionCount + " ta savol", o.duration());
                    pagePrefix = page + " / ";
                }
                case MODERN -> {
                    cb.saveState();
                    cb.setColorStroke(new Color(0xe6, 0xe2, 0xf5));
                    cb.setLineWidth(0.7f);
                    cb.moveTo(0, y + 14);
                    cb.lineTo(PageSize.A4.getWidth(), y + 14);
                    cb.stroke();
                    cb.restoreState();
                    leftText = joinNonBlank(" · ", "Har bir savolga bitta to'g'ri javob", o.duration());
                    pagePrefix = "Examaker · " + page + " / ";
                }
                default -> {
                    leftText = joinNonBlank(" · ", o.schoolName(), o.duration());
                    pagePrefix = page + " / ";
                }
            }
            if (kind == PageKind.KEY) leftText = "Javob kaliti — faqat o'qituvchi uchun";
            if (notBlank(leftText)) text(cb, leftText, bf, size, gray, Element.ALIGN_LEFT, left, y);
            float reserve = bf.getWidthPoint("99", size);
            text(cb, pagePrefix, bf, size, gray, Element.ALIGN_RIGHT, right - reserve, y);
            cb.addTemplate(total, right - reserve, y);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document document) {
            float size = o.template() == SheetTemplate.CLASSIC ? 9 : 8;
            total.beginText();
            total.setFontAndSize(f.regular(), size);
            total.setColorFill(new Color(0x77, 0x77, 0x77));
            total.setTextMatrix(0, 0);
            total.showText(String.valueOf(writer.getPageNumber() - 1));
            total.endText();
        }
    }

    // ------------------------------------------------------------------ answer key

    private void addKeyTable(Document document, String title, SortedMap<Integer, String> keys) throws DocumentException {
        SheetFonts.Family f = fonts.inter();
        Paragraph h = new Paragraph("Javoblar kaliti — " + title, font(f.heavy(), 15, INK));
        document.add(h);
        Paragraph sub = new Paragraph("Faqat o'qituvchi uchun. Har bir variant alohida qatorda.", font(f.regular(), 9, MUTED));
        sub.setSpacingAfter(12);
        document.add(sub);

        Map<Integer, List<String>> parsed = new LinkedHashMap<>();
        int max = 0;
        for (var e : keys.entrySet()) {
            List<String> letters = parseKey(e.getValue());
            parsed.put(e.getKey(), letters);
            max = Math.max(max, letters.size());
        }
        int chunk = 20;
        Color headBg = new Color(0xf1, 0xee, 0xfc);
        for (int start = 0; start < Math.max(max, 1); start += chunk) {
            int end = Math.min(max, start + chunk);
            int cols = end - start + 1;
            PdfPTable t = new PdfPTable(cols);
            t.setWidthPercentage(100);
            float[] widths = new float[cols];
            Arrays.fill(widths, 1f);
            widths[0] = 1.6f;
            t.setWidths(widths);
            t.setSpacingAfter(14);
            t.setHeaderRows(1);
            t.addCell(keyCell("Var.", f.bold(), headBg));
            for (int i = start; i < end; i++) t.addCell(keyCell(String.valueOf(i + 1), f.bold(), headBg));
            for (var e : parsed.entrySet()) {
                t.addCell(keyCell(String.valueOf(e.getKey()), f.bold(), null));
                for (int i = start; i < end; i++) {
                    t.addCell(keyCell(i < e.getValue().size() ? e.getValue().get(i) : "", f.regular(), null));
                }
            }
            document.add(t);
        }
    }

    private PdfPCell keyCell(String s, BaseFont bf, Color bg) {
        PdfPCell c = new PdfPCell(new Phrase(s, font(bf, 9.5f, INK)));
        c.setHorizontalAlignment(Element.ALIGN_CENTER);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c.setPadding(4.5f);
        c.setBorderColor(new Color(0xbb, 0xbb, 0xbb));
        c.setBorderWidth(0.6f);
        if (bg != null) c.setBackgroundColor(bg);
        return c;
    }

    /** "1-A, 2-B" → [A, B]. */
    static List<String> parseKey(String key) {
        List<String> out = new ArrayList<>();
        if (key == null || key.isBlank()) return out;
        for (String part : key.split(",")) {
            String p = part.trim();
            int dash = p.indexOf('-');
            out.add(dash >= 0 ? p.substring(dash + 1).trim() : p);
        }
        return out;
    }

    // ------------------------------------------------------------------ helpers

    static char letter(int index) {
        return LETTERS.charAt(Math.max(0, Math.min(index, LETTERS.length() - 1)));
    }

    private static PdfPCell cell() {
        PdfPCell c = new PdfPCell();
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(0);
        return c;
    }

    static Font font(BaseFont bf, float size, Color color) {
        return new Font(bf, size, Font.NORMAL, color);
    }

    static void text(PdfContentByte cb, String s, BaseFont bf, float size, Color color, int align, float x, float y) {
        ColumnText.showTextAligned(cb, align, new Phrase(s, font(bf, size, color)), x, y, 0);
    }

    /** Matn kenglikka sig'masa, shrift o'lchamini (6 pt gacha) kichraytiradi. */
    static float fit(String s, BaseFont bf, float size, float maxWidth) {
        float w = bf.getWidthPoint(s, size);
        if (w <= maxWidth || w == 0) return size;
        return Math.max(6f, size * maxWidth / w);
    }

    static Color tint(Color c, float amount) {
        return new Color(
            Math.round(c.getRed() + (255 - c.getRed()) * amount),
            Math.round(c.getGreen() + (255 - c.getGreen()) * amount),
            Math.round(c.getBlue() + (255 - c.getBlue()) * amount));
    }

    static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    static String firstNonBlank(String a, String b) {
        return notBlank(a) ? a.trim() : (b == null ? "" : b.trim());
    }

    static String joinNonBlank(String sep, String... parts) {
        StringJoiner j = new StringJoiner(sep);
        for (String p : parts) if (notBlank(p)) j.add(p.trim());
        return j.toString();
    }

    private static String safe(String s) {
        return (s == null) ? "" : s.trim();
    }
}
