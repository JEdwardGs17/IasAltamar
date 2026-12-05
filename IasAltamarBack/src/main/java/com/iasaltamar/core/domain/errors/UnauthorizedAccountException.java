package com.iasaltamar.core.domain.errors;

/**
 * The account does not belong to the authenticated client. Raised also when the account does not
 * exist, so the API never reveals which account numbers exist.
 */
public class UnauthorizedAccountException extends RuntimeException {

    public UnauthorizedAccountException() {
        super("The account does not belong to the authenticated client");
    }
}
