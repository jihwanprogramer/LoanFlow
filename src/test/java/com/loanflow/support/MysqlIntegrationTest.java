package com.loanflow.support;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.test.context.ActiveProfiles;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a Spring Boot IT that runs against MySQL 8.0.41 via Testcontainers.
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Tag(MysqlTestcontainersSupport.TAG)
@ActiveProfiles("mysql-it")
@EnabledIf("com.loanflow.support.MysqlDockerCondition#dockerAvailable")
public @interface MysqlIntegrationTest {
}
