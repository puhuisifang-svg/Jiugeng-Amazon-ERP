package com.jiugeng.erp.iam;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

class IamSessionPoolTest {
    private static final String USER_ID = "synthetic-pool-user";
    private static final String TOKEN_HASH = "synthetic-session-hash";
    private final Instant now = Instant.parse("2026-01-01T00:00:00Z");
    private HikariDataSource pool;
    private JdbcTemplate jdbc;
    private IamRepository repository;

    @BeforeEach
    void setUp() {
        var config = new HikariConfig();
        config.setJdbcUrl("jdbc:h2:mem:iam-pool-" + UUID.randomUUID()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        config.setUsername("sa");
        config.setMaximumPoolSize(1);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(2000);
        // Migrations use their own connections; only request handling is constrained by the small pool.
        Flyway.configure().dataSource(config.getJdbcUrl(), "sa", "")
                .locations("classpath:db/migration").load().migrate();
        pool = new HikariDataSource(config);
        jdbc = new JdbcTemplate(pool);
        var client = JdbcClient.create(pool);
        repository = new IamRepository(client, new RoleRepository(client));
        repository.insertUser(USER_ID, "synthetic-pool", "Synthetic pool user", null, null,
                "synthetic-unused-password-hash", IamTypes.Role.SELECTION);
        repository.insertSession("synthetic-session", USER_ID, TOKEN_HASH, now.plusSeconds(3600));
    }

    @AfterEach
    void tearDown() {
        if (pool != null) pool.close();
    }

    @Test
    void authenticatesWithOneConnection() {
        // No enclosing transaction: this is how BearerTokenFilter authenticates requests.
        var principal = repository.findActiveSession(TOKEN_HASH, now).orElseThrow();
        assertThat(principal.userId()).isEqualTo(USER_ID);
        assertThat(principal.capabilities()).contains("products.read");
        assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 5})
    void concurrentAuthenticationCompletesWithoutStarvingThePool(int poolSize) throws Exception {
        pool.setMaximumPoolSize(poolSize);
        int requests = 20;
        var ready = new CountDownLatch(requests);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(requests);
        List<Future<?>> results = new ArrayList<>();
        try {
            for (int i = 0; i < requests; i++) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                    for (int round = 0; round < 5; round++) {
                        var principal = repository.findActiveSession(TOKEN_HASH, now).orElseThrow();
                        assertThat(principal.userId()).isEqualTo(USER_ID);
                        assertThat(principal.capabilities()).contains("products.read");
                    }
                    return null;
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (var result : results) result.get(15, TimeUnit.SECONDS);
            assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
            assertThat(pool.getHikariPoolMXBean().getThreadsAwaitingConnection()).isZero();
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void rejectsInvalidSessionsAndUnavailableAccounts() {
        assertThat(repository.findActiveSession("unknown-hash", now)).isEmpty();
        assertThat(repository.findActiveSession(TOKEN_HASH, now.plusSeconds(3600))).isEmpty();
        for (String state : List.of("status='DISABLED'", "locked_at=CURRENT_TIMESTAMP",
                "deleted_at=CURRENT_TIMESTAMP")) {
            jdbc.update("UPDATE iam_user SET " + state + " WHERE id=?", USER_ID);
            assertThat(repository.findActiveSession(TOKEN_HASH, now)).isEmpty();
            jdbc.update("UPDATE iam_user SET status='ENABLED',locked_at=NULL,deleted_at=NULL WHERE id=?", USER_ID);
        }
        repository.revokeSession(TOKEN_HASH);
        assertThat(repository.findActiveSession(TOKEN_HASH, now)).isEmpty();
    }

    @Test
    void permissionsAreReevaluatedForEveryAuthentication() {
        jdbc.update("UPDATE iam_user SET must_change_password=TRUE WHERE id=?", USER_ID);
        var principal = repository.findActiveSession(TOKEN_HASH, now).orElseThrow();
        assertThat(principal.mustChangePassword()).isTrue();
        assertThat(principal.capabilities()).contains("products.read");
        jdbc.update("DELETE FROM iam_role_permission WHERE role_id='SELECTION'");
        assertThat(repository.findActiveSession(TOKEN_HASH, now).orElseThrow().capabilities()).isEmpty();
        jdbc.update("INSERT INTO iam_role_permission(role_id,permission_code) VALUES ('SELECTION','products.read')");
        assertThat(repository.findActiveSession(TOKEN_HASH, now).orElseThrow().capabilities()).contains("products.read");
        jdbc.update("UPDATE iam_role SET status='DISABLED' WHERE id='SELECTION'");
        assertThat(repository.findActiveSession(TOKEN_HASH, now).orElseThrow().capabilities()).isEmpty();
        jdbc.update("UPDATE iam_role SET status='ENABLED',deleted_at=CURRENT_TIMESTAMP WHERE id='SELECTION'");
        assertThat(repository.findActiveSession(TOKEN_HASH, now).orElseThrow().capabilities()).isEmpty();
    }
}
