package com.ielts.platform.business.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@Profile("!migrate & !migrate-repair & !schema-wait & !redis-probe")
public class SchedulingConfiguration {
}