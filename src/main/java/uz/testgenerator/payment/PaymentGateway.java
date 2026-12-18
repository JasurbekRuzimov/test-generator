package uz.testgenerator.payment;

import uz.testgenerator.domain.PaymentEntity;

/**
 * To'lov tizimi (Click, Payme) uchun kengaytirish nuqtasi.
 *
 * <p>Yangi tizim ulash uchun shu interfeysni amalga oshiruvchi Spring bean yozing
 * (masalan {@code ClickGateway}) va tizimning callback/webhook controllerida to'lov
 * tasdiqlanganda {@link PaymentService#markPaid(Long, String)} ni chaqiring. Shundan
 * keyin "Tariflar" sahifasida tizim tugmasi avtomatik paydo bo'ladi va Pro muddati
 * o'zi uzaytiriladi.
 */
public interface PaymentGateway {

    /** {@link PaymentEntity.Provider} bilan bir xil: CLICK yoki PAYME. */
    PaymentEntity.Provider provider();

    /** Tugmada ko'rinadigan nom. */
    String displayName();

    /** Merchant sozlamalari berilganmi (aks holda tugma ko'rinmaydi). */
    boolean enabled();

    /** To'lov sahifasiga yo'naltirish havolasi. {@code payment} PENDING holatida saqlangan. */
    String checkoutUrl(PaymentEntity payment, String returnUrl);
}
