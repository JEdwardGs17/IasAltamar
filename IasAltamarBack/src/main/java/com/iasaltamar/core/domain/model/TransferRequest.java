package com.iasaltamar.core.domain.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Transfer intention confirmed by an authenticated client. Its format was already validated at the edge.
 */
public record TransferRequest(
        String clientId,
        UUID idempotencyKey,
        String sourceAccount,
        String destinationAccount,
        long amount,
        String description
) {

    /** Fields are joined with the unit separator, a control character that no field can contain. */
    private static final String SEPARATOR = "\u001F";

    /**
     * SHA-256 of the business content of the request. Two requests with the same Idempotency-Key are
     * the same intention only when their hash matches.
     */
    public String hash() {
        String canonical = String.join(SEPARATOR,
                sourceAccount, destinationAccount, Long.toString(amount), description == null ? "" : description);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by every Java platform", e);
        }
    }
}
