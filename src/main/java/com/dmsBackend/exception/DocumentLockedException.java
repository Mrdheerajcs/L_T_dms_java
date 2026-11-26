package com.dmsBackend.exception;

import java.sql.Timestamp;

/**
 * Thrown when a document is checked out by another user.
 */
public class DocumentLockedException extends RuntimeException {

    private final String lockedByName;
    private final Timestamp since;

    public DocumentLockedException(String lockedByName, Timestamp since) {
        super("Document is checked out by " + lockedByName);
        this.lockedByName = lockedByName;
        this.since = since;
    }

    public String getLockedByName() { return lockedByName; }
    public Timestamp getSince() { return since; }
}