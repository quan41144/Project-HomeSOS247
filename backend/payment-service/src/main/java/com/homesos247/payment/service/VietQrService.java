package com.homesos247.payment.service;

import com.homesos247.payment.config.PaymentProperties;
import com.homesos247.payment.domain.entity.Payment;
import com.homesos247.payment.domain.entity.VietQrPaymentCode;
import com.homesos247.payment.domain.enums.PaymentTypes.OrderType;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentMethod;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentPurpose;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentStatus;
import com.homesos247.payment.domain.enums.PaymentTypes.VietQrStatus;
import com.homesos247.payment.dto.PaymentDtos.GenerateVietQrRequest;
import com.homesos247.payment.dto.PaymentDtos.VietQrResponse;
import com.homesos247.payment.exception.PaymentException;
import com.homesos247.payment.repository.PaymentRepository;
import com.homesos247.payment.repository.VietQrPaymentCodeRepository;
import com.homesos247.payment.service.IdempotencyService.IdempotentResult;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class VietQrService {

    private static final Logger log = LoggerFactory.getLogger(VietQrService.class);
    public static final String SCOPE_VIETQR_GENERATE = "public.vietqr.generate";

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom secureRandom = new SecureRandom();

    private final VietQrPaymentCodeRepository codeRepository;
    private final PaymentRepository paymentRepository;
    private final IdempotencyService idempotencyService;
    private final VietQrRateLimiter rateLimiter;
    private final PaymentProperties properties;
    private final Clock clock;
    private final MeterRegistry meterRegistry;

    public VietQrService(
            VietQrPaymentCodeRepository codeRepository,
            PaymentRepository paymentRepository,
            IdempotencyService idempotencyService,
            VietQrRateLimiter rateLimiter,
            PaymentProperties properties,
            Clock clock,
            MeterRegistry meterRegistry
    ) {
        this.codeRepository = codeRepository;
        this.paymentRepository = paymentRepository;
        this.idempotencyService = idempotencyService;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
        this.clock = clock;
        this.meterRegistry = meterRegistry;
    }

    public IdempotentResult<VietQrResponse> generate(UUID userId, GenerateVietQrRequest request, String idempotencyKey) {
        validateGenerateRequest(request);
        String key = (idempotencyKey == null || idempotencyKey.isBlank())
                ? UUID.randomUUID().toString()
                : idempotencyKey.trim();
        String paymentKey = paymentIdempotencyKey(key);
        return idempotencyService.execute(
                SCOPE_VIETQR_GENERATE,
                key,
                Map.of("userId", userId.toString(), "request", request),
                VietQrResponse.class,
                () -> createQr(userId, request.purpose(), request.amount(), request.orderId(),
                        request.orderType(), request.targetOrderId(), paymentKey, true)
        );
    }

    /** Dùng bởi PaymentService khi charge method=VIETQR (đã nằm trong transaction/idempotency của charge). */
    public VietQrResponse createOrderPaymentQr(
            UUID userId,
            UUID orderId,
            OrderType orderType,
            long amount,
            String paymentKey
    ) {
        return createQr(userId, PaymentPurpose.ORDER_PAYMENT, amount, orderId, orderType, null, paymentKey, false);
    }

    private VietQrResponse createQr(
            UUID userId,
            PaymentPurpose purpose,
            long amount,
            UUID orderId,
            OrderType orderType,
            UUID targetOrderId,
            String paymentKey,
            boolean enforceRateLimit
    ) {
        if (enforceRateLimit) {
            rateLimiter.check(userId);
        }
        Instant now = clock.instant();
        Payment payment = new Payment();
        payment.setUserId(userId);
        payment.setPurpose(purpose);
        payment.setMethod(PaymentMethod.VIETQR);
        payment.setAmount(amount);
        payment.setRefundedAmount(0L);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setIdempotencyKey(paymentKey);
        if (purpose == PaymentPurpose.ORDER_PAYMENT) {
            payment.setOrderId(orderId);
            payment.setOrderType(orderType);
        }
        payment.setCreatedAt(now);
        payment.setUpdatedAt(now);
        payment = paymentRepository.saveAndFlush(payment);

        VietQrPaymentCode code = new VietQrPaymentCode();
        code.setPaymentCode(generateUniquePaymentCode(now));
        code.setPurpose(purpose);
        code.setUserId(userId);
        code.setPaymentId(payment.getId());
        code.setTargetOrderId(targetOrderId);
        code.setAmount(amount);
        code.setStatus(VietQrStatus.PENDING);
        code.setExpiresAt(now.plus(Duration.ofMinutes(properties.getVietqr().getExpiryMinutes())));
        code.setCreatedAt(now);
        code = codeRepository.saveAndFlush(code);
        meterRegistry.counter("payment_vietqr_generated_total", "purpose", purpose.name()).increment();
        log.info("Tạo mã VietQR paymentCode={} paymentId={} userId={} purpose={} amount={} expiresAt={}",
                code.getPaymentCode(), payment.getId(), userId, purpose, amount, code.getExpiresAt());
        return toResponse(code);
    }

    @Transactional(readOnly = true)
    public VietQrResponse getByPaymentCode(String paymentCode, UUID requesterId, String requesterRole) {
        VietQrPaymentCode code = codeRepository.findByPaymentCode(paymentCode)
                .orElseThrow(() -> PaymentException.notFound("VIETQR_NOT_FOUND", "Không tìm thấy mã VietQR"));
        if (!"ADMIN".equals(requesterRole) && !code.getUserId().equals(requesterId)) {
            throw PaymentException.forbidden("FORBIDDEN", "Bạn không có quyền xem mã VietQR này");
        }
        return toResponse(code);
    }

    @Transactional(readOnly = true)
    public List<VietQrResponse> listMyCodes(UUID userId) {
        return codeRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Scheduled(fixedDelay = 30000)
    @Transactional
    public int expireCodes() {
        int expired = codeRepository.expirePending(clock.instant());
        if (expired > 0) {
            meterRegistry.counter("payment_vietqr_expired_total").increment(expired);
            log.info("Đã hết hạn {} mã VietQR quá 14 phút", expired);
        }
        return expired;
    }

    public VietQrResponse toResponse(VietQrPaymentCode code) {
        String bankCode = properties.getVietqr().getBankCode();
        String accountNo = properties.getVietqr().getAccountNo();
        String accountName = properties.getVietqr().getAccountName();
        String template = properties.getVietqr().getTemplate();
        String qrImageUrl = "https://img.vietqr.io/image/"
                + bankCode + "-" + accountNo + "-" + template + ".png"
                + "?amount=" + code.getAmount()
                + "&addInfo=" + URLEncoder.encode(code.getPaymentCode(), StandardCharsets.UTF_8)
                + "&accountName=" + URLEncoder.encode(accountName, StandardCharsets.UTF_8);
        return new VietQrResponse(
                code.getId(),
                code.getPaymentCode(),
                code.getPurpose().name(),
                code.getUserId(),
                code.getPaymentId(),
                code.getTargetOrderId(),
                code.getAmount(),
                code.getStatus().name(),
                code.getExpiresAt(),
                code.getPaidAt(),
                code.getCreatedAt(),
                bankCode,
                accountNo,
                accountName,
                code.getPaymentCode(),
                qrImageUrl
        );
    }

    private String generateUniquePaymentCode(Instant now) {
        for (int attempt = 0; attempt < 5; attempt++) {
            StringBuilder sb = new StringBuilder("HS247")
                    .append(Long.toString(now.toEpochMilli(), 36).toUpperCase());
            for (int i = 0; i < 4; i++) {
                sb.append(CODE_ALPHABET.charAt(secureRandom.nextInt(CODE_ALPHABET.length())));
            }
            String code = sb.toString();
            if (codeRepository.findByPaymentCode(code).isEmpty()) {
                return code;
            }
        }
        throw new IllegalStateException("Không sinh được payment_code duy nhất");
    }

    private void validateGenerateRequest(GenerateVietQrRequest request) {
        if (request.purpose() == null) {
            throw PaymentException.badRequest("INVALID_VIETQR_REQUEST", "Thiếu purpose");
        }
        if (request.amount() <= 0) {
            throw PaymentException.badRequest("INVALID_AMOUNT", "Số tiền phải lớn hơn 0");
        }
        if (request.purpose() == PaymentPurpose.ORDER_PAYMENT) {
            if (request.orderId() == null || request.orderType() == null) {
                throw PaymentException.badRequest("INVALID_VIETQR_REQUEST", "ORDER_PAYMENT phải có orderId và orderType");
            }
        }
    }

    static String paymentIdempotencyKey(String key) {
        String candidate = "vqr:" + key;
        return candidate.length() <= 120 ? candidate : IdempotencyService.sha256Hex(candidate);
    }
}
