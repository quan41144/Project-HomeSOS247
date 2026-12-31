<#
.SYNOPSIS
  Kiểm thử E2E nạp ví VietQR 5.000 đ qua Gateway (dùng khi đã cấu hình SePay + ngrok).

.DESCRIPTION
  1. Đăng nhập tài khoản smoke qua Gateway (/api/v1/auth/login).
  2. Gọi POST /api/v1/vietqr/generate (WALLET_TOPUP, mặc định 5.000 đ) và in thông tin QR + link ảnh QR.
  3. Poll GET /api/v1/vietqr/{paymentCode} tới khi PAID / EXPIRED / CANCELLED.
  4. In số dư ví trước/sau và snapshot DB (bank_transfers, wallet_transactions, wallets, payment_webhook_events)
     để dán vào docs/bien_ban_test_webhook_5000d.md.

.EXAMPLE
  .\infra\scripts\sepay-e2e-test.ps1
  .\infra\scripts\sepay-e2e-test.ps1 -NoPoll
  .\infra\scripts\sepay-e2e-test.ps1 -Phone 0998887771 -Password 'SmokePass@2026!' -Amount 5000
#>
param(
    [string]$GatewayUrl = "http://localhost:8080",
    [string]$Phone = "0998887771",
    [string]$Password = "SmokePass@2026!",
    [long]$Amount = 5000,
    [string]$Purpose = "WALLET_TOPUP",
    [int]$TimeoutSeconds = 180,
    [switch]$NoPoll
)

$ErrorActionPreference = "Stop"
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch {}

function Invoke-JsonPost {
    param([string]$Uri, [object]$Body, [hashtable]$Headers)
    $json = $Body | ConvertTo-Json -Compress -Depth 5
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($json)
    try {
        return Invoke-RestMethod -Method Post -Uri $Uri -Headers $Headers -ContentType "application/json; charset=utf-8" -Body $bytes -TimeoutSec 20
    } catch {
        $detail = $_.ErrorDetails.Message
        if (-not $detail -and $_.Exception.Response) {
            try {
                $reader = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream())
                $detail = $reader.ReadToEnd()
            } catch {}
        }
        throw "POST $Uri lỗi: $($_.Exception.Message) $detail"
    }
}

function Invoke-JsonGet {
    param([string]$Uri, [hashtable]$Headers)
    try {
        return Invoke-RestMethod -Method Get -Uri $Uri -Headers $Headers -TimeoutSec 20
    } catch {
        $detail = $_.ErrorDetails.Message
        throw "GET $Uri lỗi: $($_.Exception.Message) $detail"
    }
}

Write-Host "== 1. Đăng nhập qua Gateway =="
$login = Invoke-JsonPost -Uri "$GatewayUrl/api/v1/auth/login" `
    -Headers @{ "X-Device-Id" = "sepay-e2e-device"; "X-Device-Name" = "SePay E2E"; "X-Device-Platform" = "DESKTOP" } `
    -Body @{ phoneNumber = $Phone; password = $Password }
$token = $login.data.accessToken
$userId = $login.data.user.id
if (-not $token) { throw "Không lấy được accessToken. Kiểm tra tài khoản smoke ($Phone) đã xác minh email chưa." }
$authHeaders = @{ Authorization = "Bearer $token" }
Write-Host "user=$userId"

Write-Host "== 2. Số dư ví trước khi nạp =="
$walletBefore = Invoke-JsonGet -Uri "$GatewayUrl/api/v1/wallets/me" -Headers $authHeaders
Write-Host ("real_balance={0} demo_balance={1} total={2}" -f $walletBefore.data.realBalance, $walletBefore.data.demoBalance, $walletBefore.data.totalSpendable)

Write-Host "== 3. Tạo mã VietQR $Amount đ ($Purpose) =="
$idemKey = "sepay-e2e-" + [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$genHeaders = @{ Authorization = "Bearer $token"; "Idempotency-Key" = $idemKey }
$qr = Invoke-JsonPost -Uri "$GatewayUrl/api/v1/vietqr/generate" -Headers $genHeaders `
    -Body @{ purpose = $Purpose; amount = $Amount }
$d = $qr.data
Write-Host ("paymentCode    = {0}" -f $d.paymentCode)
Write-Host ("transferContent= {0}" -f $d.transferContent)
Write-Host ("bank/account   = {0} / {1} ({2})" -f $d.bankCode, $d.accountNo, $d.accountName)
Write-Host ("amount         = {0} VND" -f $d.amount)
Write-Host ("expiresAt      = {0}" -f $d.expiresAt)
Write-Host ("qrImageUrl     = {0}" -f $d.qrImageUrl)
Write-Host "Chuyển khoản đúng số tiền và ghi đúng nội dung paymentCode ở trên; mã hết hạn sau 14 phút."
if ($NoPoll) { return }

Write-Host "== 4. Chờ webhook SePay (poll tối đa $TimeoutSeconds giây) =="
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
$status = $d.status
$lastPaidAt = $null
while ((Get-Date) -lt $deadline) {
    $cur = Invoke-JsonGet -Uri "$GatewayUrl/api/v1/vietqr/$($d.paymentCode)" -Headers $authHeaders
    $status = $cur.data.status
    if ($status -ne "PENDING") {
        $lastPaidAt = $cur.data.paidAt
        break
    }
    Start-Sleep -Seconds 3
}
Write-Host "Trạng thái mã VietQR: $status"
if ($status -ne "PAID") {
    Write-Warning "Chưa nhận được thanh toán (status=$status). Kiểm tra ngrok/SePay webhook URL và docker logs homesos-payment."
    return
}
Write-Host "paidAt = $lastPaidAt"

Write-Host "== 5. Số dư ví sau khi nạp =="
$walletAfter = Invoke-JsonGet -Uri "$GatewayUrl/api/v1/wallets/me" -Headers $authHeaders
Write-Host ("real_balance={0} demo_balance={1} total={2}" -f $walletAfter.data.realBalance, $walletAfter.data.demoBalance, $walletAfter.data.totalSpendable)

Write-Host "== 6. Snapshot DB phục vụ biên bản =="
if (Get-Command docker -ErrorAction SilentlyContinue) {
    $code = $d.paymentCode
    $sql = @"
select provider, provider_tx_id, transfer_type, amount, content, account_number, transfer_time, match_status, processed_at
from bank_transfers
where content ilike '%$code%'
order by created_at desc;
select payment_code, purpose, amount, status, expires_at, paid_at
from vietqr_payment_codes where payment_code = '$code';
select p.id, p.purpose, p.method, p.amount, p.status, p.paid_at
from payments p join vietqr_payment_codes c on c.payment_id = p.id
where c.payment_code = '$code';
select transaction_type, pocket, direction, amount, balance_after_real, balance_after_demo, entry_group_id, bank_transfer_id, created_at
from wallet_transactions
where user_id = '$userId'
order by created_at desc limit 5;
select real_balance, demo_balance from wallets where user_id = '$userId';
select count(*) as unmatched_rows from unmatched_bank_transfers u
join bank_transfers b on b.id = u.bank_transfer_id
where b.content ilike '%$code%';
"@
    docker exec homesos-postgres psql -U postgres -d payment_db -c $sql
} else {
    Write-Warning "Không tìm thấy docker CLI để query DB snapshot."
}

Write-Host ""
Write-Host "== Gợi ý kiểm tra chống trùng =="
Write-Host "Vào SePay Dashboard -> Webhooks -> lịch sử giao dịch -> Gửi lại webhook (Resend) cho giao dịch vừa rồi,"
Write-Host "rồi kiểm tra log: docker logs --tail 50 homesos-payment | Select-String 'duplicate|DUPLICATE|Webhook'"
Write-Host "và xác nhận real_balance không tăng lần 2."
