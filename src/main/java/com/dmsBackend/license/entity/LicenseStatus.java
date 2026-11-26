package com.dmsBackend.license.entity;

public enum LicenseStatus {
    ACTIVE,      // valid, full access
    GRACE,       // expired but within grace period
    EXPIRED,     // expired and past grace → read-only
    REVOKED,     // server said revoked → read-only
    NOT_ACTIVATED, // no license at all → block admin login
    INVALID      // payload tampered → read-only
}