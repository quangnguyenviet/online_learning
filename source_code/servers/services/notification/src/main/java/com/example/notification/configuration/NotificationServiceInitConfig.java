package com.example.notification.configuration;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@Slf4j
public class NotificationServiceInitConfig {
    @Value ("${spring.mail.username}")
    private String mailUsername;
    @Bean
    ApplicationRunner notificationServiceRunner() {
        log.debug("Spring mail username: {}", mailUsername);
        return args -> log.info("Running notification service");
    }
}
