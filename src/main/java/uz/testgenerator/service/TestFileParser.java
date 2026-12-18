package uz.testgenerator.service;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.io.InputStream;
import java.util.*;

@Component
public class TestFileParser {

    public ParsedTest parse(MultipartFile file) throws IOException {
        String name = Optional.ofNullable(file.getOriginalFilename()).orElse("").toLowerCase(Locale.ROOT);
        if (name.endsWith(".docx")) {
            return parseDocx(file);
        }
        if (name.endsWith(".xlsx")) {
            try (InputStream in = file.getInputStream()) {
                return parseXlsx(in);
            }
        }
        return parseTxt(file);
    }

    public ParsedTest parseTxt(MultipartFile file) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                lines.add(line);
            }
        }
        return parseLines(lines);
    }

    public ParsedTest parseDocx(MultipartFile file) throws IOException {
        List<String> lines = new ArrayList<>();
        try (XWPFDocument doc = new XWPFDocument(file.getInputStream())) {
            // Word "A)" ni ko'pincha avtomatik ro'yxatga aylantiradi: shunda harf matnda bo'lmaydi.
            // Bunday ro'yxat elementlariga harfni o'zimiz qo'shamiz (ketma-ket: A, B, C, D).
            int letterIndex = 0;
            for (XWPFParagraph p : doc.getParagraphs()) {
                String text = p.getText() == null ? "" : p.getText();
                if (isLetterList(p) && !text.isBlank()) {
                    text = (char) ('A' + Math.min(letterIndex, 25)) + ") " + text.trim();
                    letterIndex++;
                } else {
                    letterIndex = 0;
                }
                lines.add(text);
            }
        }
        return parseLines(lines);
    }

    private static boolean isLetterList(XWPFParagraph p) {
        if (p.getNumID() == null) return false;
        String fmt = p.getNumFmt();
        return "upperLetter".equals(fmt) || "lowerLetter".equals(fmt);
    }

    /**
     * Excel shablon: birinchi varaq, har savol bitta qatorda.
     * Ustunlar: Savol | A | B | C | D | Javob. Birinchi qator sarlavha bo'lsa, o'tkazib yuboriladi.
     */
    public ParsedTest parseXlsx(InputStream in) throws IOException {
        List<ParsedQuestion> questions = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        DataFormatter fmt = new DataFormatter();

        try (Workbook wb = new XSSFWorkbook(in)) {
            Sheet sheet = wb.getSheetAt(0);
            for (Row row : sheet) {
                String[] c = new String[6];
                for (int i = 0; i < 6; i++) {
                    c[i] = row.getCell(i) == null ? "" : fmt.formatCellValue(row.getCell(i)).trim();
                }
                if (Arrays.stream(c).allMatch(String::isEmpty)) continue;

                int rowNo = row.getRowNum() + 1;
                if (rowNo == 1 && !isAnswerLetter(c[5])) continue; // sarlavha qatori

                try {
                    if (c[0].isEmpty()) throw new IllegalArgumentException("savol matni bo'sh.");
                    for (int i = 1; i <= 4; i++) {
                        if (c[i].isEmpty()) throw new IllegalArgumentException((char) ('A' + i - 1) + " varianti bo'sh.");
                    }
                    if (!isAnswerLetter(c[5])) {
                        throw new IllegalArgumentException("\"Javob\" ustunida A, B, C yoki D bo'lishi kerak.");
                    }
                    int correct = Character.toUpperCase(c[5].charAt(0)) - 'A';
                    questions.add(new ParsedQuestion(c[0], List.of(c[1], c[2], c[3], c[4]), correct));
                } catch (IllegalArgumentException ex) {
                    errors.add(rowNo + "-qator: " + ex.getMessage());
                }
            }
        } catch (org.apache.poi.EmptyFileException | org.apache.poi.openxml4j.exceptions.NotOfficeXmlFileException ex) {
            errors.add("Faylni Excel (XLSX) sifatida o'qib bo'lmadi.");
        }
        return new ParsedTest(questions, errors);
    }

    private static boolean isAnswerLetter(String v) {
        return v != null && v.length() == 1 && "ABCDabcd".indexOf(v.charAt(0)) >= 0;
    }

    private ParsedTest parseLines(List<String> rawLines) {

        List<String> lines = rawLines.stream()
            .map(l -> l == null ? "" : l.stripTrailing())
            .toList();

        List<List<String>> blocks = new ArrayList<>();
        List<String> current = new ArrayList<>();
        for (String line : lines) {
            if (line.trim().equals("---")) {
                if (!current.isEmpty()) {
                    blocks.add(current);
                    current = new ArrayList<>();
                }
                continue;
            }
            if (!line.isBlank()) current.add(line);
        }
        if (!current.isEmpty()) blocks.add(current);

        List<ParsedQuestion> questions = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        // Sarlavha yoki izohdan iborat bloklar (Q:/A)/ANS: qatori yo'q) e'tiborga olinmaydi.
        blocks.removeIf(b -> b.stream().noneMatch(TestFileParser::isQuestionLine));

        for (int i = 0; i < blocks.size(); i++) {
            List<String> b = blocks.get(i);
            try {
                questions.add(parseQuestionBlock(b));
            } catch (IllegalArgumentException ex) {
                errors.add("Savol #" + (i + 1) + ": " + ex.getMessage());
            }
        }

        return new ParsedTest(questions, errors);
    }

    private static boolean isQuestionLine(String raw) {
        String line = raw.trim();
        String upper = line.toUpperCase(Locale.ROOT);
        return upper.startsWith("Q:") || upper.startsWith("ANS:") || line.matches("^[A-Da-d]\\).*");
    }

    private ParsedQuestion parseQuestionBlock(List<String> block) {
        String qText = null;
        Map<Character, String> opts = new LinkedHashMap<>();
        Character ans = null;

        for (String raw : block) {
            String line = raw.trim();
            if (line.toUpperCase(Locale.ROOT).startsWith("Q:")) {
                qText = line.substring(2).trim();
            } else if (line.matches("^[A-Da-d]\\).*")) {
                char key = Character.toUpperCase(line.charAt(0));
                String text = line.substring(2).trim();
                opts.put(key, text);
            } else if (line.toUpperCase(Locale.ROOT).startsWith("ANS:")) {
                String v = line.substring(4).trim();
                if (v.isEmpty()) throw new IllegalArgumentException("ANS bo'sh.");
                ans = Character.toUpperCase(v.charAt(0));
            }
        }

        if (qText == null || qText.isBlank()) throw new IllegalArgumentException("Q: topilmadi yoki bo'sh.");
        for (char c : new char[]{'A','B','C','D'}) {
            if (!opts.containsKey(c) || opts.get(c).isBlank()) {
                throw new IllegalArgumentException(c + ") varianti yo'q yoki bo'sh.");
            }
        }
        if (ans == null || (ans < 'A' || ans > 'D')) throw new IllegalArgumentException("ANS noto'g'ri. A/B/C/D bo'lishi kerak.");

        List<String> options = List.of(opts.get('A'), opts.get('B'), opts.get('C'), opts.get('D'));
        int correctIndex = ans - 'A';
        return new ParsedQuestion(qText, options, correctIndex);
    }

    public record ParsedTest(List<ParsedQuestion> questions, List<String> errors) {}
    public record ParsedQuestion(String text, List<String> options, int correctIndex) {}
}
