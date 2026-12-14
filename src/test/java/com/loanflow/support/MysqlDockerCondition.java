package com.loanflow.support;

import org.testcontainers.DockerClientFactory;

public final class MysqlDockerCondition {

    private MysqlDockerCondition() {
    }

    public static boolean dockerAvailable() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable ex) {
            return false;
        }
    }
}
