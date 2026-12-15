package com.scwms.procurement.domain;

public enum PurchaseOrderStatus {
    DRAFT,
    SUBMITTED,
    APPROVED,
    PARTIALLY_RECEIVED,
    RECEIVED,
    CANCELLED;

    public boolean isEditable() {
        return this == DRAFT;
    }

    public boolean isTerminal() {
        return this == RECEIVED || this == CANCELLED;
    }
}