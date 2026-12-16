package com.scwms.analytics.repository;

import com.scwms.analytics.domain.AlertStatus;
import com.scwms.analytics.entity.OperationalAlert;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OperationalAlertRepository extends JpaRepository<OperationalAlert, UUID> {
    boolean existsByReferenceKeyAndStatusIn(String referenceKey, List<AlertStatus> statuses);
    Page<OperationalAlert> findByStatusOrderByCreatedAtDesc(AlertStatus status, Pageable pageable);
    Page<OperationalAlert> findAllByOrderByCreatedAtDesc(Pageable pageable);
}