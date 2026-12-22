package com.intellermatrix.tasdeeq.server.support;

import io.restassured.RestAssured;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTestSupport {

    // Started once per JVM and shared by every IT class (singleton container pattern);
    // intentionally never closed — Testcontainers' Ryuk reaper stops them at JVM exit.
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("tasdeeq")
                    .withUsername("tasdeeq")
                    .withPassword("tasdeeq");

    @SuppressWarnings("resource")
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine")
                    .withExposedPorts(6379)
                    .waitingFor(Wait.forListeningPort());

    static {
        POSTGRES.start();
        REDIS.start();
    }

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired protected MockMvc mockMvc;
    @Autowired protected DbOperations dbOperations;
    @LocalServerPort protected int port;

    // protected, not package-private: Cucumber doesn't invoke JUnit Jupiter's @BeforeEach at all
    // (it has its own hook model), so VerificationLifecycleSteps calls this directly from a
    // io.cucumber.java.Before hook instead -- that only compiles if a different-package subclass
    // can see it.
    @BeforeEach
    protected void resetState() {
        RestAssured.baseURI = "http://localhost";
        RestAssured.port = port;
        dbOperations.clearDatabase();
        dbOperations.flushRedis();
    }
}
