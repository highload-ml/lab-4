package ru.itmo.highload_ml.files;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;
import ru.itmo.highload_ml.security.ReactiveApiSecurity;

@SpringBootApplication
@EnableScheduling
@Import(ReactiveApiSecurity.class)
public class FileServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(FileServiceApplication.class, args);
    }
}
