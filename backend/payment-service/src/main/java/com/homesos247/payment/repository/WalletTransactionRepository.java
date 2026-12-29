package com.homesos247.payment.repository;

import com.homesos247.payment.domain.entity.WalletTransaction;
import com.homesos247.payment.domain.enums.PaymentTypes.Direction;
import com.homesos247.payment.domain.enums.PaymentTypes.TransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, UUID> {

    Page<WalletTransaction> findByWalletIdOrderByCreatedAtDesc(UUID walletId, Pageable pageable);

    Page<WalletTransaction> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    List<WalletTransaction> findByEntryGroupIdOrderByCreatedAtAsc(UUID entryGroupId);

    @Query("""
            select coalesce(sum(case
                when t.transactionType = :debitType and t.direction = :debit then t.amount
                when t.transactionType = :creditType and t.direction = :credit then -t.amount
                else 0 end), 0)
            from WalletTransaction t
            where t.createdAt >= :from and t.createdAt < :to
            """)
    long sumNetRevenue(
            @Param("debitType") TransactionType debitType,
            @Param("creditType") TransactionType creditType,
            @Param("debit") Direction debit,
            @Param("credit") Direction credit,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    @Query("""
            select coalesce(sum(t.amount), 0)
            from WalletTransaction t
            where t.transactionType = :type and t.direction = :direction
              and t.createdAt >= :from and t.createdAt < :to
            """)
    long sumByTypeAndDirectionInRange(
            @Param("type") TransactionType type,
            @Param("direction") Direction direction,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    @Query(value = """
            select to_char((created_at at time zone :tz)::date, 'YYYY-MM-DD') as day,
                   coalesce(sum(case when transaction_type = 'REAL_PAYMENT' and direction = 'DEBIT' then amount
                                     when transaction_type = 'REAL_PAYMENT_REFUND' and direction = 'CREDIT' then -amount
                                     else 0 end), 0) as real_revenue,
                   coalesce(sum(case when transaction_type = 'DEMO_CREDIT' and direction = 'DEBIT' then amount
                                     when transaction_type = 'DEMO_CREDIT_REFUND' and direction = 'CREDIT' then -amount
                                     else 0 end), 0) as demo_order_value
            from wallet_transactions
            where created_at >= :from and created_at < :to
            group by 1
            order by 1
            """, nativeQuery = true)
    List<Object[]> dailyRevenue(@Param("from") Instant from, @Param("to") Instant to, @Param("tz") String timezone);

    @Query(value = """
            select coalesce(sum(case when direction = 'CREDIT' then amount else -amount end), 0)
            from wallet_transactions
            where wallet_id = :walletId and pocket = :pocket
            """, nativeQuery = true)
    long sumLedgerBalance(@Param("walletId") UUID walletId, @Param("pocket") String pocket);

    @Query(value = """
            select wallet_id, pocket, coalesce(sum(case when direction = 'CREDIT' then amount else -amount end), 0)
            from wallet_transactions
            group by wallet_id, pocket
            """, nativeQuery = true)
    List<Object[]> sumLedgerBalancesGrouped();

    @Query(value = """
            select p.id
            from payments p
            left join payment_allocations a on a.payment_id = p.id
            where p.status in ('COMPLETED', 'REFUNDED', 'PARTIALLY_REFUNDED')
            group by p.id, p.amount
            having coalesce(sum(a.amount), 0) <> p.amount
            """, nativeQuery = true)
    List<UUID> findPaymentsWithAllocationMismatch();
}
