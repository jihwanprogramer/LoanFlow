package com.loanflow.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Shared MySQL 8.0.41 Testcontainers lifecycle for LoanFlow ITs.
 * One container per JVM; lazy start; no AWS / host ops DB.
 */
public final class MysqlTestcontainersSupport {

    public static final String IMAGE = "mysql:8.0.41";
    public static final String TAG = "mysql";

    private static final Object LOCK = new Object();
    private static volatile MySQLContainer mysql;

    private MysqlTestcontainersSupport() {
    }

    public static MySQLContainer mysql() {
        MySQLContainer local = mysql;
        if (local == null) {
            synchronized (LOCK) {
                local = mysql;
                if (local == null) {
                    local = new MySQLContainer(DockerImageName.parse(IMAGE))
                            .withDatabaseName("loanflow_it")
                            .withUsername("loanflow_it")
                            .withPassword("loanflow_it")
                            .withCommand(
                                    "--character-set-server=utf8mb4",
                                    "--collation-server=utf8mb4_unicode_ci",
                                    "--transaction-isolation=REPEATABLE-READ",
                                    "--innodb-lock-wait-timeout=5");
                    local.start();
                    mysql = local;
                }
            }
        }
        return local;
    }

    public static void registerDatasource(DynamicPropertyRegistry registry) {
        MySQLContainer container = mysql();
        registry.add("spring.datasource.url", container::getJdbcUrl);
        registry.add("spring.datasource.username", container::getUsername);
        registry.add("spring.datasource.password", container::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    public static String resolvedImageName() {
        return mysql().getDockerImageName();
    }
}
