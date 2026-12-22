package com.example.api.workflow;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The engine reads time through this bean so SLA deadlines are testable. */
@Configuration
public class WorkflowClockConfig {

    @Bean
    public Clock workflowClock() {
        return Clock.systemUTC();
    }
}
