package uz.testgenerator.service;

import java.util.List;

/** Shablon rasmlari uchun namuna savollar (to'g'ri javob har doim berilgan indeksda). */
final class SampleSheetData {

    private SampleSheetData() {}

    private static final List<PdfRenderService.SheetQuestion> QUESTIONS = List.of(
        q("120 ning 35% ini toping.", 2, "40", "48", "42", "36"),
        q("Tenglamani yeching: 2x − 7 = 15", 0, "x = 11", "x = 22", "x = 4", "x = 8"),
        q("Ifodani soddalashtiring: 5a − 2(a − 3)", 2, "3a − 6", "3a + 3", "3a + 6", "7a − 6"),
        q("To'g'ri burchakli uchburchakning katetlari 6 va 8. Gipotenuzani toping.", 3, "9", "12", "14", "10"),
        q("Velosipedchi 3 soatda 45 km yurdi. Uning tezligi qancha?", 0, "15 km/soat", "18 km/soat", "135 km/soat", "12 km/soat"),
        q("Kvadratning perimetri 36 sm. Uning yuzini toping.", 0, "81 sm²", "64 sm²", "36 sm²", "72 sm²"),
        q("Qaysi son tub son?", 3, "51", "91", "57", "59"),
        q("Qaysi kasr eng katta?", 2, "2/3", "7/12", "5/6", "3/4"),
        q("To'g'ri to'rtburchakning tomonlari 5 sm va 12 sm. Diagonalini toping.", 2, "15 sm", "11 sm", "13 sm", "17 sm"),
        q("Aylananing radiusi 7 sm. Diametrini toping.", 1, "21 sm", "14 sm", "7 sm", "49 sm"),
        q("Hisoblang: 3/4 + 5/8", 1, "1 1/8", "1 3/8", "8/12", "1 1/4"),
        q("Uchburchak ichki burchaklarining yig'indisi necha gradus?", 1, "360°", "180°", "270°", "90°"),
        q("(a + b)² ifodaning yoyilmasi qaysi?", 3, "a² + b²", "a² − 2ab + b²", "2a + 2b", "a² + 2ab + b²"),
        q("√144 + √81 = ?", 3, "19", "15", "25", "21"),
        q("−8 + 15 − (−3) = ?", 2, "26", "4", "10", "−10"),
        q("Tengsizlikni yeching: 3x + 2 > 11", 2, "x < 3", "x > 4", "x > 3", "x > 9"),
        q("Muntazam oltiburchakning har bir ichki burchagi necha gradus?", 3, "135°", "108°", "60°", "120°"),
        q("Tenglamalar sistemasini yeching: x + y = 10, x − y = 4", 1, "(6; 4)", "(7; 3)", "(8; 2)", "(3; 7)"),
        q("0,25 sonini oddiy kasr ko'rinishida yozing.", 1, "2/5", "1/4", "25/10", "1/25"),
        q("2⁵ · 2³ ko'paytmani hisoblang.", 2, "512", "64", "256", "128")
    );

    static List<PdfRenderService.SheetQuestion> questions() {
        return QUESTIONS;
    }

    private static PdfRenderService.SheetQuestion q(String text, int correct, String... options) {
        return new PdfRenderService.SheetQuestion(text, List.of(options), correct);
    }
}
