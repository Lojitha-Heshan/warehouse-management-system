package com.scwms.analytics.repository;

import com.scwms.analytics.entity.KpiSnapshot;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface KpiSnapshotRepository extends JpaRepository<KpiSnapshot, UUID> {
    Page<KpiSnapshot> findAllByOrderByCapturedAtDesc(Pageable pageable);
}