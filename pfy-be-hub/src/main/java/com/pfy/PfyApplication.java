package com.pfy;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class PfyApplication {

    public static void main(String[] args) {
        // Timestamps are stored as UTC; pin the JVM so DB round-trips are timezone-proof.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(PfyApplication.class, args);
    }
}
