package ru.itmo.highload_ml.shared.security;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;

@Component
@Profile({"bootstrap", "recover-supervisor"})
@RequiredArgsConstructor
public class AccountInitializationRunner implements ApplicationRunner {
    private final AccountInitializer initializer;
    private final Environment environment;
    private final ConfigurableApplicationContext context;
    public void run(ApplicationArguments args) {
        if (!"none".equals(environment.getProperty("spring.main.web-application-type")))
            throw new IllegalStateException("Account initialization must run offline (web-application-type=none)");
        boolean recovery = environment.matchesProfiles("recover-supervisor");
        initializer.initialize(environment.getProperty("BOOTSTRAP_NICKNAME"), environment.getProperty("BOOTSTRAP_PASSWORD"), recovery);
        context.close();
    }
}
