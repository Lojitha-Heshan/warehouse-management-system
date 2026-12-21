package com.scwms.fulfilment.entity;

import com.scwms.fulfilment.domain.OrderStatus;
import com.scwms.fulfilment.domain.ShipmentStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CustomerOrderAndShipmentEntityTest {

    private CustomerOrder newOrder() {
        return new CustomerOrder(
                "ORD-100", "Acme Ltd", "ops@acme.test", "123 Main St",
                UUID.randomUUID(), "fragile", "heshan"
        );
    }

    @Test
    void customerOrder_addLineTotalsAndValidLifecycleTransitions() {
        CustomerOrder order = newOrder();
        CustomerOrderLine l1 = new CustomerOrderLine(UUID.randomUUID(), "SKU-1", "Bolt", 3, new BigDecimal("12.50"));
        CustomerOrderLine l2 = new CustomerOrderLine(UUID.randomUUID(), "SKU-2", "Freebie", 2, null);
        order.addLine(l1);
        order.addLine(l2);

        assertSame(order, l1.getOrder());
        assertEquals(BigDecimal.ZERO, l2.getUnitPrice());
        assertEquals(0, new BigDecimal("37.50").compareTo(order.getTotalAmount()));
        assertEquals(OrderStatus.PENDING, order.getStatus());

        assertThrows(IllegalStateException.class, order::markDispatched);
        assertThrows(IllegalStateException.class, order::markDelivered);

        order.markReserved();
        assertEquals(OrderStatus.RESERVED, order.getStatus());
        assertThrows(IllegalStateException.class, order::markReserved);

        order.markDispatched();
        assertEquals(OrderStatus.DISPATCHED, order.getStatus());
        assertThrows(IllegalStateException.class, order::markCancelled);

        order.markDelivered();
        assertEquals(OrderStatus.DELIVERED, order.getStatus());
        assertThrows(IllegalStateException.class, order::markDelivered);
        assertThrows(IllegalStateException.class, order::markCancelled);

        CustomerOrder cancelledFromPending = newOrder();
        cancelledFromPending.markCancelled();
        assertEquals(OrderStatus.CANCELLED, cancelledFromPending.getStatus());

        CustomerOrder cancelledFromReserved = newOrder();
        cancelledFromReserved.markReserved();
        cancelledFromReserved.markCancelled();
        assertEquals(OrderStatus.CANCELLED, cancelledFromReserved.getStatus());
    }

    @Test
    void shipment_transitionsSetDeliveredAtAndBlockInvalidChanges() {
        CustomerOrder order = newOrder();
        Shipment shipment = new Shipment("SHP-1", order, "DHL", "TRK-1", "heshan");

        assertEquals(ShipmentStatus.DISPATCHED, shipment.getStatus());
        assertNull(shipment.getDeliveredAt());
        assertThrows(IllegalStateException.class, () -> shipment.updateStatus(ShipmentStatus.DISPATCHED));

        shipment.updateStatus(ShipmentStatus.IN_TRANSIT);
        assertEquals(ShipmentStatus.IN_TRANSIT, shipment.getStatus());
        assertNull(shipment.getDeliveredAt());
        assertThrows(IllegalStateException.class, () -> shipment.updateStatus(ShipmentStatus.DISPATCHED));

        shipment.updateStatus(ShipmentStatus.DELIVERED);
        assertEquals(ShipmentStatus.DELIVERED, shipment.getStatus());
        assertNotNull(shipment.getDeliveredAt());
        assertThrows(IllegalStateException.class, () -> shipment.updateStatus(ShipmentStatus.IN_TRANSIT));
    }
}
