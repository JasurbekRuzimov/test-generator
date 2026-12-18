package uz.testgenerator.payment;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.testgenerator.domain.PaymentEntity;
import uz.testgenerator.repo.PaymentRepository;
import uz.testgenerator.repo.UserRepository;
import uz.testgenerator.service.NotFoundException;
import uz.testgenerator.service.PlanService;

import java.time.Instant;
import java.util.List;

/** To'lovlar: admin qo'lda bergan Pro ham, keyin Click/Payme orqali to'langani ham shu yerda yoziladi. */
@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final PlanService planService;
    private final List<PaymentGateway> gateways;

    public PaymentService(PaymentRepository paymentRepository, UserRepository userRepository,
                          PlanService planService, List<PaymentGateway> gateways) {
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.planService = planService;
        this.gateways = gateways;
    }

    /** "Tariflar" sahifasida ko'rinadigan, sozlangan to'lov tizimlari. Hozircha bo'sh. */
    public List<PaymentGateway> enabledGateways() {
        return gateways.stream().filter(PaymentGateway::enabled).toList();
    }

    /** Admin Pro berganda: to'lov tarixi uchun MANUAL yozuv va Pro muddati. {@code months <= 0}: muddatsiz. */
    @Transactional
    public PaymentEntity grantManually(Long userId, int months, String note) {
        var user = userRepository.findById(userId).orElseThrow(() -> new NotFoundException("Foydalanuvchi topilmadi"));
        long amount = months > 0 ? planService.proPriceUzs() * months : 0;
        PaymentEntity p = paymentRepository.save(new PaymentEntity(user, PaymentEntity.Provider.MANUAL, Math.max(months, 0), amount, note));
        p.markPaid(Instant.now(), null);
        planService.grantPro(userId, months);
        return p;
    }

    /** To'lov tizimi uchun: PENDING to'lov ochadi (checkout'dan oldin). */
    @Transactional
    public PaymentEntity createPending(Long userId, PaymentEntity.Provider provider, int months) {
        var user = userRepository.getReferenceById(userId);
        return paymentRepository.save(new PaymentEntity(user, provider, months, planService.proPriceUzs() * months, null));
    }

    /** To'lov tizimi tasdiqlaganda chaqiriladi. Qayta chaqirilsa, Pro ikki marta uzaytirilmaydi. */
    @Transactional
    public void markPaid(Long paymentId, String externalId) {
        PaymentEntity p = paymentRepository.findById(paymentId).orElseThrow(() -> new NotFoundException("To'lov topilmadi"));
        if (p.getStatus() == PaymentEntity.Status.PAID) return;
        p.markPaid(Instant.now(), externalId);
        planService.grantPro(p.getUser().getId(), p.getMonths());
    }

    @Transactional(readOnly = true)
    public List<PaymentEntity> history(Long userId) {
        return paymentRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }
}
