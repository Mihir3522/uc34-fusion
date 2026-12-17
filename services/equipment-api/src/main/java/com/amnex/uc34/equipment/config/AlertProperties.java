package com.amnex.uc34.equipment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Alert policy parameters (same defaults as the evaluation harness). */
@ConfigurationProperties(prefix = "uc34.alerts")
public record AlertProperties(int k, int n, int clearWindows, long cooldownSeconds, int healthSampleSeconds,
                              long graceSeconds) {
}
