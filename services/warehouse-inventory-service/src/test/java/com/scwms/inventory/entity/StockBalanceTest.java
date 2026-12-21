package com.scwms.inventory.entity;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StockBalanceTest {

    private StockBalance newBalance() {
        Warehouse warehouse = new Warehouse("WH-01", "Central Hub", "Colombo", 1000);
        CatalogItem item = new CatalogItem("SKU-01", "Pallet Jack", null, "Equipment", "UNIT", 5, new BigDecimal("100.00"));
        return new StockBalance(warehouse, item);
    }

    @Test
    void receiveReserveReleaseDispatchAndAdjustOut_trackQuantitiesAccurately() {
        StockBalance balance = newBalance();
        assertEquals(0, balance.getOnHandQty());
        assertEquals(0, balance.getReservedQty());
        assertEquals(0, balance.getAvailableQty());

        balance.receive(20);
        assertEquals(20, balance.getOnHandQty());
        assertEquals(20, balance.getAvailableQty());

        balance.reserve(8);
        assertEquals(20, balance.getOnHandQty());
        assertEquals(8, balance.getReservedQty());
        assertEquals(12, balance.getAvailableQty());

        balance.releaseReservation(3);
        assertEquals(5, balance.getReservedQty());
        assertEquals(15, balance.getAvailableQty());

        balance.dispatch(4, true);
        assertEquals(16, balance.getOnHandQty());
        assertEquals(1, balance.getReservedQty());
        assertEquals(15, balance.getAvailableQty());

        balance.dispatch(5, false);
        assertEquals(11, balance.getOnHandQty());
        assertEquals(1, balance.getReservedQty());
        assertEquals(10, balance.getAvailableQty());

        balance.adjustOut(3);
        assertEquals(8, balance.getOnHandQty());
        assertEquals(1, balance.getReservedQty());
        assertEquals(7, balance.getAvailableQty());
    }

    @Test
    void mutators_withNonPositiveQuantity_throwIllegalArgumentException() {
        StockBalance balance = newBalance();
        for (int bad : new int[]{0, -5}) {
            assertThrows(IllegalArgumentException.class, () -> balance.receive(bad));
            assertThrows(IllegalArgumentException.class, () -> balance.dispatch(bad, false));
            assertThrows(IllegalArgumentException.class, () -> balance.dispatch(bad, true));
            assertThrows(IllegalArgumentException.class, () -> balance.reserve(bad));
            assertThrows(IllegalArgumentException.class, () -> balance.releaseReservation(bad));
            assertThrows(IllegalArgumentException.class, () -> balance.adjustOut(bad));
        }
    }

    @Test
    void mutators_withInsufficientStock_throwIllegalStateException() {
        StockBalance balance = newBalance();
        balance.receive(5);
        balance.reserve(3);

        assertThrows(IllegalStateException.class, () -> balance.reserve(3));
        assertThrows(IllegalStateException.class, () -> balance.releaseReservation(4));
        assertThrows(IllegalStateException.class, () -> balance.dispatch(4, true));
        assertThrows(IllegalStateException.class, () -> balance.dispatch(3, false));
        assertThrows(IllegalStateException.class, () -> balance.adjustOut(3));
    }
}
