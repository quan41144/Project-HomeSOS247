package com.homesos247.payment.repository;

import com.homesos247.payment.domain.entity.ReconciliationRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReconciliationRunRepository extends JpaRepository<ReconciliationRun, UUID> {

    List<ReconciliationRun> findTop20ByOrderByCreatedAtDesc();
}
