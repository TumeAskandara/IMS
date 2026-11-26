package com.ims.tenant;

/**
 * Raised when code tries to touch data that does not belong to the active company.
 * Mapped to HTTP 404 so a company can never even learn that another company's record exists.
 */
public class TenantViolationException extends RuntimeException {

    public TenantViolationException(String message) {
        super(message);
    }
}
