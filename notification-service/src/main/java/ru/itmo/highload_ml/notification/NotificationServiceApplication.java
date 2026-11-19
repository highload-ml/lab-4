package ru.itmo.highload_ml.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import ru.itmo.highload_ml.notification.application.Notifications;
import ru.itmo.highload_ml.security.ReactiveApiSecurity;

@SpringBootApplication
@Import(ReactiveApiSecurity.class)
public class NotificationServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }

    @Bean
    Notifications notifications(Notifications.Store store) {
        return new Notifications(store);
    }
}
