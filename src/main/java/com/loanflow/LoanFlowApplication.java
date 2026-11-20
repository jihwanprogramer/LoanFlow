package com.loanflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@SpringBootApplication
@EnableJpaAuditing
public class LoanFlowApplication {

    public static void main(String[] args) {
        SpringApplication.run(LoanFlowApplication.class, args);
    }

}
