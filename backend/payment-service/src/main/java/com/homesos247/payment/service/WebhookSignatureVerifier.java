package com.homesos247.payment.service;

import com.homesos247.payment.config.PaymentProperties;
import com.homesos247.payment.domain.enums.PaymentTypes.Provider;
import com.homesos247.payment.domain.enums.PaymentTypes.TransferType;
import com.homesos247.payment.exception.PaymentException;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Xác thực chữ ký webhook payOS / SePay và chuẩn hóa payload về VerifiedWebhook.
 * - SePay: HMAC-SHA256(rawBody, sepayHmacSecret) ở header X-Signature (hex, có thể có tiền tố sha256=),
 *   hoặc header Authorization: Apikey <sepayApiKey> nếu chỉ cấu hình API key.
 * - payOS: HMAC-SHA256 chuỗi sorted "k=v&..." của object data (checksumKey) so với field signature / x-signature.
 * - Chống replay: kiểm tra header X-Timestamp (epoch giây/mili) nếu có, lệch tối đa maxTimestampSkewSeconds.
 */
@Component
public class WebhookSignatureVerifier {

    public static final String DEV_SIMULATION_SECRET = "homesos247-dev-simulation-secret";

    private static final Pattern PAYMENT_CODE_PATTERN = Pattern.compile("(?i)HS247[A-Z0-9]{4,}");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter VN_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final PaymentProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public WebhookSignatureVerifier(PaymentProperties properties, ObjectMapper objectMapper, Clock clock) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public record VerifiedWebhook(
            Provider provider,
            String providerTxId,
            String eventKey,
            String eventType,
            TransferType transferType,
            long amount,
            String content,
            String accountNumber,
            Instant transferTime
    ) {
    }

    public VerifiedWebhook verifyAndParse(String providerSegment, Map<String, String> headers, String rawBody) {
        Provider provider = parseProvider(providerSegment);
        if (rawBody == null || rawBody.isBlank()) {
            throw PaymentException.badRequest("INVALID_WEBHOOK_PAYLOAD", "Webhook body rỗng");
        }
        Map<String, Object> root;
        try {
            root = objectMapper.readValue(rawBody, MAP_TYPE);
        } catch (JacksonException ex) {
            throw PaymentException.badRequest("INVALID_WEBHOOK_PAYLOAD", "Webhook body không phải JSON hợp lệ");
        }
        if (root == null) {
            throw PaymentException.badRequest("INVALID_WEBHOOK_PAYLOAD", "Webhook body không phải JSON object");
        }
        checkTimestampSkew(headers, root);
        if (provider == Provider.SEPAY) {
            verifySepay(headers, rawBody);
            return parseSepay(root);
        }
        verifyPayos(headers, root);
        return parsePayos(root);
    }

    private Provider parseProvider(String segment) {
        if (segment == null) {
            throw PaymentException.badRequest("UNSUPPORTED_PROVIDER", "Thiếu provider");
        }
        return switch (segment.trim().toLowerCase()) {
            case "sepay" -> Provider.SEPAY;
            case "payos" -> Provider.PAYOS;
            default -> throw PaymentException.badRequest("UNSUPPORTED_PROVIDER", "Provider không được hỗ trợ: " + segment);
        };
    }

    private void verifySepay(Map<String, String> headers, String rawBody) {
        String hmacSecret = properties.getWebhook().getSepayHmacSecret();
        String apiKey = properties.getWebhook().getSepayApiKey();
        boolean hasHmac = hmacSecret != null && !hmacSecret.isBlank();
        boolean hasApiKey = apiKey != null && !apiKey.isBlank();
        if (!hasHmac && !hasApiKey) {
            throw PaymentException.unauthorized("WEBHOOK_NOT_CONFIGURED",
                    "Chưa cấu hình SEPAY_HMAC_SECRET/SEPAY_API_KEY để xác thực webhook");
        }
        // SePay Dashboard cho phép xác thực bằng API Key (Authorization: Apikey ...) hoặc chữ ký HMAC
        // (X-SePay-Signature / X-Signature). Khi cấu hình cả hai, chấp nhận nếu MỘT trong hai hợp lệ.
        if (hasHmac && isValidSepaySignature(headers, rawBody, hmacSecret)) {
            return;
        }
        if (hasApiKey && isValidSepayApiKey(headers, apiKey)) {
            return;
        }
        if (hasHmac) {
            String signature = sepaySignatureHeader(headers);
            if (signature == null || signature.isBlank()) {
                throw PaymentException.unauthorized("INVALID_WEBHOOK_SIGNATURE", "Thiếu chữ ký webhook SePay");
            }
            throw PaymentException.unauthorized("INVALID_WEBHOOK_SIGNATURE", "Chữ ký webhook SePay không hợp lệ");
        }
        throw PaymentException.unauthorized("INVALID_WEBHOOK_SIGNATURE", "API key webhook SePay không hợp lệ");
    }

    private String sepaySignatureHeader(Map<String, String> headers) {
        String signature = headerIgnoreCase(headers, "X-SePay-Signature");
        if (signature == null || signature.isBlank()) {
            signature = headerIgnoreCase(headers, "X-Signature");
        }
        return signature;
    }

    private boolean isValidSepaySignature(Map<String, String> headers, String rawBody, String hmacSecret) {
        String signature = sepaySignatureHeader(headers);
        if (signature == null || signature.isBlank()) {
            return false;
        }
        String normalized = signature.trim().toLowerCase();
        if (normalized.startsWith("sha256=")) {
            normalized = normalized.substring("sha256=".length());
        }
        String expected = hmacSha256Hex(rawBody, hmacSecret);
        return constantTimeEquals(normalized, expected);
    }

    private boolean isValidSepayApiKey(Map<String, String> headers, String apiKey) {
        String auth = headerIgnoreCase(headers, "Authorization");
        String providedKey = auth != null && auth.regionMatches(true, 0, "Apikey ", 0, 7)
                ? auth.substring(7).trim()
                : headerIgnoreCase(headers, "X-Api-Key");
        return providedKey != null && constantTimeEquals(providedKey, apiKey);
    }

    @SuppressWarnings("unchecked")
    private void verifyPayos(Map<String, String> headers, Map<String, Object> root) {
        String checksumKey = properties.getWebhook().getPayosChecksumKey();
        if (checksumKey == null || checksumKey.isBlank()) {
            throw PaymentException.unauthorized("WEBHOOK_NOT_CONFIGURED",
                    "Chưa cấu hình PAYOS_CHECKSUM_KEY để xác thực webhook");
        }
        Object dataObj = root.get("data");
        if (!(dataObj instanceof Map<?, ?>)) {
            throw PaymentException.badRequest("INVALID_WEBHOOK_PAYLOAD", "Thiếu object data của payOS");
        }
        Map<String, Object> data = (Map<String, Object>) dataObj;
        String signature = textOrNull(root, "signature");
        if (signature == null || signature.isBlank()) {
            signature = headerIgnoreCase(headers, "x-signature");
        }
        if (signature == null || signature.isBlank()) {
            throw PaymentException.unauthorized("INVALID_WEBHOOK_SIGNATURE", "Thiếu chữ ký webhook payOS");
        }
        String expected = payosDataSignature(data, checksumKey);
        if (!constantTimeEquals(signature.trim().toLowerCase(), expected)) {
            throw PaymentException.unauthorized("INVALID_WEBHOOK_SIGNATURE", "Chữ ký webhook payOS không hợp lệ");
        }
    }

    private VerifiedWebhook parseSepay(Map<String, Object> root) {
        String txId = firstText(root, "id", "referenceCode", "transactionId", "transaction_id");
        if (txId == null) {
            throw PaymentException.badRequest("INVALID_WEBHOOK_PAYLOAD", "Thiếu mã giao dịch SePay");
        }
        Long amount = firstLong(root, "transferAmount", "amount");
        if (amount == null || amount <= 0) {
            throw PaymentException.badRequest("INVALID_WEBHOOK_PAYLOAD", "Số tiền webhook SePay không hợp lệ");
        }
        String content = firstText(root, "content", "description", "code");
        String accountNumber = firstText(root, "accountNumber", "account_number");
        String typeRaw = firstText(root, "transferType", "transfer_type", "type");
        TransferType transferType = (typeRaw != null && typeRaw.equalsIgnoreCase("out"))
                ? TransferType.OUT : TransferType.IN;
        Instant transferTime = parseSepayTime(firstText(root, "transactionDate", "transferTime", "transfer_time"));
        String eventKey = txId + ":" + amount + ":" + (content == null ? "" : content);
        if (eventKey.length() > 160) {
            eventKey = IdempotencyService.sha256Hex(eventKey);
        }
        return new VerifiedWebhook(
                Provider.SEPAY, txId, eventKey, "SEPAY_TRANSACTION", transferType,
                amount, content, accountNumber, transferTime);
    }

    @SuppressWarnings("unchecked")
    private VerifiedWebhook parsePayos(Map<String, Object> root) {
        Map<String, Object> data = (Map<String, Object>) root.get("data");
        String txId = firstText(data, "reference", "transactionId");
        if (txId == null) {
            String orderCode = firstText(data, "orderCode");
            String txTime = firstText(data, "transactionDateTime");
            if (orderCode != null) {
                txId = orderCode + (txTime == null ? "" : "-" + txTime);
            }
        }
        if (txId == null) {
            throw PaymentException.badRequest("INVALID_WEBHOOK_PAYLOAD", "Thiếu mã giao dịch payOS");
        }
        Long amount = firstLong(data, "amount");
        if (amount == null || amount <= 0) {
            throw PaymentException.badRequest("INVALID_WEBHOOK_PAYLOAD", "Số tiền webhook payOS không hợp lệ");
        }
        String content = firstText(data, "description", "content");
        String accountNumber = firstText(data, "accountNumber");
        String typeRaw = firstText(data, "transferType", "type");
        TransferType transferType = (typeRaw != null && typeRaw.equalsIgnoreCase("out"))
                ? TransferType.OUT : TransferType.IN;
        Instant transferTime = parseIsoOrVnTime(firstText(data, "transactionDateTime", "transferTime"));
        String eventKey = "payos:" + txId + ":" + amount;
        if (eventKey.length() > 160) {
            eventKey = IdempotencyService.sha256Hex(eventKey);
        }
        return new VerifiedWebhook(
                Provider.PAYOS, txId, eventKey, "PAYOS_PAYMENT", transferType,
                amount, content, accountNumber, transferTime);
    }

    public static String extractPaymentCode(String content) {
        if (content == null || content.isBlank()) {
            return null;
        }
        Matcher matcher = PAYMENT_CODE_PATTERN.matcher(content);
        return matcher.find() ? matcher.group().toUpperCase() : null;
    }

    public static String hmacSha256Hex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Không tính được HMAC-SHA256", ex);
        }
    }

    /** Theo spec payOS: sort key alphabetically, bỏ field null/rỗng, nối key=value bằng & rồi HMAC-SHA256. */
    public static String payosDataSignature(Map<String, ?> data, String checksumKey) {
        TreeMap<String, String> sorted = new TreeMap<>();
        for (Map.Entry<String, ?> entry : data.entrySet()) {
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }
            String str = String.valueOf(value);
            if (str.isEmpty()) {
                continue;
            }
            sorted.put(entry.getKey(), str);
        }
        StringBuilder payload = new StringBuilder();
        for (Map.Entry<String, String> entry : sorted.entrySet()) {
            if (!payload.isEmpty()) {
                payload.append('&');
            }
            payload.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return hmacSha256Hex(payload.toString(), checksumKey);
    }

    public static boolean constantTimeEquals(String provided, String expected) {
        if (provided == null || expected == null) {
            return false;
        }
        return MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8)
        );
    }

    private void checkTimestampSkew(Map<String, String> headers, Map<String, Object> root) {
        long maxSkew = properties.getWebhook().getMaxTimestampSkewSeconds();
        if (maxSkew <= 0) {
            return;
        }
        String rawTs = headerIgnoreCase(headers, "X-Timestamp");
        if (rawTs == null || rawTs.isBlank()) {
            rawTs = textOrNull(root, "timestamp");
        }
        if (rawTs == null || rawTs.isBlank()) {
            return;
        }
        try {
            long value = Long.parseLong(rawTs.trim());
            Instant ts = value > 10_000_000_000L ? Instant.ofEpochMilli(value) : Instant.ofEpochSecond(value);
            long diff = Math.abs(clock.instant().getEpochSecond() - ts.getEpochSecond());
            if (diff > maxSkew) {
                throw PaymentException.unauthorized("WEBHOOK_TIMESTAMP_EXPIRED",
                        "Webhook timestamp lệch quá " + maxSkew + " giây (chống replay)");
            }
        } catch (NumberFormatException ex) {
            throw PaymentException.badRequest("INVALID_WEBHOOK_PAYLOAD", "X-Timestamp không hợp lệ");
        }
    }

    private String headerIgnoreCase(Map<String, String> headers, String name) {
        if (headers == null) {
            return null;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private String firstText(Map<String, Object> map, String... names) {
        if (map == null) {
            return null;
        }
        for (String name : names) {
            String value = textOrNull(map, name);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private String textOrNull(Map<String, Object> map, String name) {
        Object value = map.get(name);
        if (value == null || value instanceof Map<?, ?> || value instanceof Iterable<?>) {
            return null;
        }
        return String.valueOf(value);
    }

    private Long firstLong(Map<String, Object> map, String... names) {
        if (map == null) {
            return null;
        }
        for (String name : names) {
            Object value = map.get(name);
            if (value instanceof Number number) {
                return number.longValue();
            }
            if (value instanceof String str) {
                try {
                    return Long.parseLong(str.replace(",", "").trim());
                } catch (NumberFormatException ignored) {
                    // thử field tiếp theo
                }
            }
        }
        return null;
    }

    private Instant parseSepayTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return clock.instant();
        }
        try {
            return LocalDateTime.parse(raw.trim(), VN_DATE_TIME).atZone(VN_ZONE).toInstant();
        } catch (DateTimeParseException ignored) {
            return parseIsoOrVnTime(raw);
        }
    }

    private Instant parseIsoOrVnTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return clock.instant();
        }
        String trimmed = raw.trim();
        try {
            return OffsetDateTime.parse(trimmed).toInstant();
        } catch (DateTimeParseException ignored) {
            // thử format VN
        }
        try {
            return LocalDateTime.parse(trimmed, VN_DATE_TIME).atZone(VN_ZONE).toInstant();
        } catch (DateTimeParseException ignored) {
            return clock.instant();
        }
    }
}
