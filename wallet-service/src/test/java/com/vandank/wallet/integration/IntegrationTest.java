package com.vandank.wallet.integration;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class for integration tests: the WHOLE application (Flyway, JPA, security, caching)
 * against a real PostgreSQL 16 running in Docker via Testcontainers.
 *
 * <pre>
 *  JUnit ─► Spring test context (cached, shared by all subclasses)
 *              └─ @Bean PostgreSQLContainer ─► Docker: postgres:16-alpine on a random port
 *                    @ServiceConnection ─► spring.datasource.* points at that container
 *              └─ Flyway runs V1..V4 on the empty DB ─► Hibernate validates the schema
 * </pre>
 *
 * The container is a Spring bean, so it lives exactly as long as the cached context: started once
 * for the whole test run, not once per test class. Tests share the database, so each test creates
 * its own users/wallets and asserts on those, never on global row counts.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(IntegrationTest.Containers.class)
public abstract class IntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Containers {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:16-alpine");
        }
    }
}
