package com.iasaltamar.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Connection settings and the pool used by transfers.
 */
@ConfigurationProperties(prefix = "altamar.database")
public record DatabaseProperties(
        String host,
        int port,
        String name,
        String username,
        String password,
        Pool writePool
) {

    /**
     * @param lockTimeout null when the workload takes no row locks
     */
    public record Pool(int maxSize, Duration maxAcquireTime, Duration statementTimeout, Duration lockTimeout) {
    }
}
