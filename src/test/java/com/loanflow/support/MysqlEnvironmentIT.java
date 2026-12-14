package com.loanflow.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Records MySQL version + transaction isolation for the verification report.
 */
@SpringBootTest
@MysqlIntegrationTest
class MysqlEnvironmentIT extends MysqlItSupport {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("MySQL Testcontainers reports 8.0.41 and REPEATABLE-READ isolation")
    void reportsVersionAndIsolation() {
        String version = jdbcTemplate.queryForObject("SELECT VERSION()", String.class);
        String isolation = jdbcTemplate.queryForObject(
                "SELECT @@transaction_isolation", String.class);
        Integer lockWait = jdbcTemplate.queryForObject(
                "SELECT @@innodb_lock_wait_timeout", Integer.class);

        System.out.println("MYSQL_IT_IMAGE=" + MysqlTestcontainersSupport.resolvedImageName());
        System.out.println("MYSQL_IT_VERSION=" + version);
        System.out.println("MYSQL_IT_ISOLATION=" + isolation);
        System.out.println("MYSQL_IT_LOCK_WAIT_TIMEOUT=" + lockWait);

        assertThat(version).startsWith("8.0.41");
        assertThat(isolation).isEqualToIgnoringCase("REPEATABLE-READ");
        assertThat(lockWait).isEqualTo(5);
    }
}
