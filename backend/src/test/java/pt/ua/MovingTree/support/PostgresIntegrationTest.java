package pt.ua.MovingTree.support;

import java.nio.file.Path;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

public abstract class PostgresIntegrationTest {
    private static final DockerImageName TIMESCALE =
            DockerImageName.parse("timescale/timescaledb:2.18.2-pg16").asCompatibleSubstituteFor("postgres");
    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(TIMESCALE);

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", POSTGRES::getDriverClassName);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "5");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("simulator.api-key", () -> "test-simulator-api-key");
        registry.add("ticket.photo.storage-dir",
                () -> Path.of("target", "test-ticket-photos").toAbsolutePath().toString());
    }
}
