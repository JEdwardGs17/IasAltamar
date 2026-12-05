package com.iasaltamar.config;

import io.r2dbc.pool.ConnectionPool;
import io.r2dbc.pool.ConnectionPoolConfiguration;
import io.r2dbc.postgresql.PostgresqlConnectionConfiguration;
import io.r2dbc.postgresql.PostgresqlConnectionFactory;
import io.r2dbc.spi.ConnectionFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * Connection pool of the transfers. Bounds how long a request waits for a connection, a lock or a
 * statement, so a saturated database answers fast with a retryable 503 instead of piling up requests.
 */
@Configuration
public class DatabaseConfig {

    /** Spring Data repositories and the transaction manager use it. */
    @Bean(destroyMethod = "dispose")
    public ConnectionPool connectionFactory(DatabaseProperties properties) {
        return pool("write", properties, properties.writePool());
    }

    private static ConnectionPool pool(String name, DatabaseProperties properties, DatabaseProperties.Pool pool) {
        Map<String, String> sessionOptions = new HashMap<>();
        sessionOptions.put("TimeZone", "UTC");
        sessionOptions.put("statement_timeout", Long.toString(pool.statementTimeout().toMillis()));
        if (pool.lockTimeout() != null) {
            sessionOptions.put("lock_timeout", Long.toString(pool.lockTimeout().toMillis()));
        }
        ConnectionFactory connectionFactory = new PostgresqlConnectionFactory(PostgresqlConnectionConfiguration.builder()
                .host(properties.host())
                .port(properties.port())
                .database(properties.name())
                .username(properties.username())
                .password(properties.password())
                .applicationName("ias-altamar-" + name)
                .options(sessionOptions)
                .build());
        return new ConnectionPool(ConnectionPoolConfiguration.builder(connectionFactory)
                .name(name)
                .initialSize(Math.min(2, pool.maxSize()))
                .maxSize(pool.maxSize())
                .maxAcquireTime(pool.maxAcquireTime())
                .build());
    }
}
