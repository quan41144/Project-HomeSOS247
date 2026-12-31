package com.homesos247.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.payment")
public class PaymentProperties {

    private final VietQr vietqr = new VietQr();
    private final Webhook webhook = new Webhook();
    private final Idempotency idempotency = new Idempotency();
    private final Revenue revenue = new Revenue();
    private final Reconciliation reconciliation = new Reconciliation();
    private final AdminCredit adminCredit = new AdminCredit();

    public VietQr getVietqr() { return vietqr; }
    public Webhook getWebhook() { return webhook; }
    public Idempotency getIdempotency() { return idempotency; }
    public Revenue getRevenue() { return revenue; }
    public Reconciliation getReconciliation() { return reconciliation; }
    public AdminCredit getAdminCredit() { return adminCredit; }

    public static class VietQr {
        private int expiryMinutes = 14;
        private int rateLimitPerMinute = 10;
        private String bankCode = "MB";
        private String accountNo = "0000000000";
        private String accountName = "HOME SOS 247";
        private String template = "compact2";

        public int getExpiryMinutes() { return expiryMinutes; }
        public void setExpiryMinutes(int expiryMinutes) { this.expiryMinutes = expiryMinutes; }
        public int getRateLimitPerMinute() { return rateLimitPerMinute; }
        public void setRateLimitPerMinute(int rateLimitPerMinute) { this.rateLimitPerMinute = rateLimitPerMinute; }
        public String getBankCode() { return bankCode; }
        public void setBankCode(String bankCode) { this.bankCode = bankCode; }
        public String getAccountNo() { return accountNo; }
        public void setAccountNo(String accountNo) { this.accountNo = accountNo; }
        public String getAccountName() { return accountName; }
        public void setAccountName(String accountName) { this.accountName = accountName; }
        public String getTemplate() { return template; }
        public void setTemplate(String template) { this.template = template; }
    }

    public static class Webhook {
        private String payosChecksumKey = "";
        private String sepayHmacSecret = "";
        private String sepayApiKey = "";
        private long maxTimestampSkewSeconds = 300;
        private boolean simulationEnabled = false;

        public String getPayosChecksumKey() { return payosChecksumKey; }
        public void setPayosChecksumKey(String payosChecksumKey) { this.payosChecksumKey = payosChecksumKey; }
        public String getSepayHmacSecret() { return sepayHmacSecret; }
        public void setSepayHmacSecret(String sepayHmacSecret) { this.sepayHmacSecret = sepayHmacSecret; }
        public String getSepayApiKey() { return sepayApiKey; }
        public void setSepayApiKey(String sepayApiKey) { this.sepayApiKey = sepayApiKey; }
        public long getMaxTimestampSkewSeconds() { return maxTimestampSkewSeconds; }
        public void setMaxTimestampSkewSeconds(long maxTimestampSkewSeconds) { this.maxTimestampSkewSeconds = maxTimestampSkewSeconds; }
        public boolean isSimulationEnabled() { return simulationEnabled; }
        public void setSimulationEnabled(boolean simulationEnabled) { this.simulationEnabled = simulationEnabled; }
    }

    public static class Idempotency {
        private long ttlHours = 24;
        private long inProgressWaitMillis = 1500;

        public long getTtlHours() { return ttlHours; }
        public void setTtlHours(long ttlHours) { this.ttlHours = ttlHours; }
        public long getInProgressWaitMillis() { return inProgressWaitMillis; }
        public void setInProgressWaitMillis(long inProgressWaitMillis) { this.inProgressWaitMillis = inProgressWaitMillis; }
    }

    public static class Revenue {
        private String timezone = "Asia/Ho_Chi_Minh";

        public String getTimezone() { return timezone; }
        public void setTimezone(String timezone) { this.timezone = timezone; }
    }

    public static class Reconciliation {
        private String cron = "0 0 2 * * *";

        public String getCron() { return cron; }
        public void setCron(String cron) { this.cron = cron; }
    }

    public static class AdminCredit {
        private long maxSingleAmount = 10_000_000L;

        public long getMaxSingleAmount() { return maxSingleAmount; }
        public void setMaxSingleAmount(long maxSingleAmount) { this.maxSingleAmount = maxSingleAmount; }
    }
}
