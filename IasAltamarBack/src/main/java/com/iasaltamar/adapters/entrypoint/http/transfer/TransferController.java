package com.iasaltamar.adapters.entrypoint.http.transfer;

import com.iasaltamar.adapters.entrypoint.http.AuthenticatedClient;
import com.iasaltamar.adapters.entrypoint.http.error.ApiError;
import com.iasaltamar.core.domain.dto.TransferResult;
import com.iasaltamar.core.domain.dto.TransferView;
import com.iasaltamar.core.ports.input.TransferUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.List;

@RestController
@RequestMapping("/v1/transferencias")
@RequiredArgsConstructor
public class TransferController {

    private final TransferUseCase transferUseCase;
    private final TransferInputValidator validator;

    /**
     * 201 when the transfer is applied now, 200 when the same intention was already applied, and 422
     * when it is rejected (a repeated rejected intention gets the same 422).
     */
    @PostMapping
    public Mono<ResponseEntity<?>> transfer(
            AuthenticatedClient client,
            @RequestHeader(name = TransferInputValidator.IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @RequestBody(required = false) TransferDto.Request body) {
        return Mono.fromSupplier(() -> validator.toTransferRequest(client.id(), idempotencyKey, body))
                .flatMap(transferUseCase::transfer)
                .map(TransferController::toResponse);
    }

    private static ResponseEntity<?> toResponse(TransferResult result) {
        TransferView transfer = result.transfer();
        if (!transfer.isApplied()) {
            ApiError rejection = ApiError.from(transfer.rejectionReason());
            return ResponseEntity.status(rejection.status()).body(rejection.body(List.of()));
        }
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(TransferDto.Response.fromDomain(transfer));
    }
}
