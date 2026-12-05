package com.iasaltamar.core.domain.dto;

/**
 * Outcome of a transfer request: processed now, or the original outcome of a repeated intention.
 */
public record TransferResult(TransferView transfer, boolean replayed) {

    public static TransferResult processed(TransferView transfer) {
        return new TransferResult(transfer, false);
    }

    public static TransferResult replayed(TransferView transfer) {
        return new TransferResult(transfer, true);
    }
}
