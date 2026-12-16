package com.scwms.fulfilment.repository;

import com.scwms.fulfilment.domain.ShipmentStatus;
import com.scwms.fulfilment.entity.Shipment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ShipmentRepository extends JpaRepository<Shipment, UUID> {

    boolean existsByShipmentNumberIgnoreCase(String shipmentNumber);

    boolean existsByTrackingNumberIgnoreCase(String trackingNumber);

    boolean existsByOrderId(UUID orderId);

    @EntityGraph(attributePaths = {"order"})
    Optional<Shipment> findWithOrderById(UUID id);

    @EntityGraph(attributePaths = {"order"})
    Optional<Shipment> findByOrderId(UUID orderId);

    @EntityGraph(attributePaths = {"order"})
    Page<Shipment> findByStatus(ShipmentStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"order"})
    Page<Shipment> findAll(Pageable pageable);
}