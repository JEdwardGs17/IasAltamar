package com.iasaltamar.adapters.entrypoint.http;

import com.iasaltamar.adapters.entrypoint.http.error.ApiError;
import com.iasaltamar.adapters.entrypoint.http.error.ApiException;
import org.springframework.core.MethodParameter;
import org.springframework.web.reactive.BindingContext;
import org.springframework.web.reactive.result.method.HandlerMethodArgumentResolver;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.regex.Pattern;

/**
 * Resolves {@link AuthenticatedClient} from X-Cliente-Id; a missing or malformed header is a 401.
 */
public class AuthenticatedClientArgumentResolver implements HandlerMethodArgumentResolver {

    public static final String CLIENT_ID_HEADER = "X-Cliente-Id";

    private static final Pattern CLIENT_ID = Pattern.compile("[A-Z]-\\d{4,10}");

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return AuthenticatedClient.class.equals(parameter.getParameterType());
    }

    @Override
    public Mono<Object> resolveArgument(MethodParameter parameter, BindingContext bindingContext,
                                        ServerWebExchange exchange) {
        String clientId = exchange.getRequest().getHeaders().getFirst(CLIENT_ID_HEADER);
        if (clientId == null || !CLIENT_ID.matcher(clientId).matches()) {
            return Mono.error(new ApiException(ApiError.UNAUTHENTICATED));
        }
        return Mono.just(new AuthenticatedClient(clientId));
    }
}
