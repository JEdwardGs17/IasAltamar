package com.iasaltamar.adapters.entrypoint.http;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * One line per request with status and duration. Account numbers in the URI are masked by the
 * logging pattern; request bodies are never logged.
 */
@Slf4j
@Component
public class AccessLogFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        long start = System.nanoTime();
        return chain.filter(exchange).doFinally(signal -> log.info("{} {} {} dur={}ms",
                exchange.getRequest().getMethod(),
                exchange.getRequest().getURI().getRawPath()
                        + (exchange.getRequest().getURI().getRawQuery() == null ? "" : "?" + exchange.getRequest().getURI().getRawQuery()),
                exchange.getResponse().getStatusCode() == null ? "-" : exchange.getResponse().getStatusCode().value(),
                (System.nanoTime() - start) / 1_000_000));
    }
}
