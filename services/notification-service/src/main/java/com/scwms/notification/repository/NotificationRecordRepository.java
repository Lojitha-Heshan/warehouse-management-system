package com.scwms.notification.repository;

import com.scwms.notification.domain.NotificationStatus;
import com.scwms.notification.entity.NotificationRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface NotificationRecordRepository extends JpaRepository<NotificationRecord, UUID> {

    Optional<NotificationRecord> findByIdempotencyKey(String idempotencyKey);

    Page<NotificationRecord> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<NotificationRecord> findByStatusOrderByCreatedAtDesc(NotificationStatus status, Pageable pageable);

    Page<NotificationRecord> findByRecipientOrderByCreatedAtDesc(String recipient, Pageable pageable);

    Page<NotificationRecord> findByRecipientAndStatusOrderByCreatedAtDesc(
            String recipient,
            NotificationStatus status,
            Pageable pageable
    );

    long countByStatus(NotificationStatus status);
}