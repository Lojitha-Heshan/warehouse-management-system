package com.scwms.fulfilment.repository;

import com.scwms.fulfilment.domain.OrderStatus;
import com.scwms.fulfilment.entity.CustomerOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, UUID> {

    boolean existsByOrderNumberIgnoreCase(String orderNumber);

    @EntityGraph(attributePaths = {"lines"})
    Optional<CustomerOrder> findWithLinesById(UUID id);

    @EntityGraph(attributePaths = {"lines"})
    Page<CustomerOrder> findByStatus(OrderStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"lines"})
    Page<CustomerOrder> findAll(Pageable pageable);
}