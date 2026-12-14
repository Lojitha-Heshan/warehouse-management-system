package com.scwms.common;

/**
 * Central role constants matching Keycloak realm 'scwms'.
 * Prevents typo-driven authorization bugs across microservices.
 */
public final class Roles {

    private Roles() {
    }

    // Raw role names (used inside @PreAuthorize("hasRole(...)"))
    public static final String ADMIN = "ADMIN";
    public static final String WAREHOUSE_MANAGER = "WAREHOUSE_MANAGER";
    public static final String PROCUREMENT_OFFICER = "PROCUREMENT_OFFICER";
    public static final String WAREHOUSE_OPERATOR = "WAREHOUSE_OPERATOR";
    public static final String FULFILMENT_OPERATOR = "FULFILMENT_OPERATOR";
    public static final String ANALYST = "ANALYST";
    public static final String INTERNAL_SERVICE = "INTERNAL_SERVICE";

    // Spring Security authority names (prefixed with ROLE_)
    public static final String ROLE_ADMIN = "ROLE_" + ADMIN;
    public static final String ROLE_WAREHOUSE_MANAGER = "ROLE_" + WAREHOUSE_MANAGER;
    public static final String ROLE_PROCUREMENT_OFFICER = "ROLE_" + PROCUREMENT_OFFICER;
    public static final String ROLE_WAREHOUSE_OPERATOR = "ROLE_" + WAREHOUSE_OPERATOR;
    public static final String ROLE_FULFILMENT_OPERATOR = "ROLE_" + FULFILMENT_OPERATOR;
    public static final String ROLE_ANALYST = "ROLE_" + ANALYST;
    public static final String ROLE_INTERNAL_SERVICE = "ROLE_" + INTERNAL_SERVICE;
}