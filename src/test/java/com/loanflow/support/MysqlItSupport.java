package com.loanflow.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Shared DynamicPropertySource for MySQL Testcontainers ITs.
 * Concrete tests should extend this and use {@link MysqlIntegrationTest}.
 */
public abstract class MysqlItSupport {

    @DynamicPropertySource
    static void mysqlProps(DynamicPropertyRegistry registry) {
        MysqlTestcontainersSupport.registerDatasource(registry);
    }
}
