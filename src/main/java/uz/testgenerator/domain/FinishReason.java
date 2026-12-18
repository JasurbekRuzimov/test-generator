package uz.testgenerator.domain;

/** Talaba testi nima sababdan yakunlandi. */
public enum FinishReason {
    /** Talaba o'zi "Yakunlash" ni bosdi. */
    SUBMITTED,
    /** Vaqt tugadi. */
    TIME_UP,
    /** To'liq ekrandan chiqish/oynani almashtirish chegarasidan oshdi (anti-cheating). */
    VIOLATIONS,
    /** O'qituvchi imtihonni yakunladi. */
    CLOSED
}
