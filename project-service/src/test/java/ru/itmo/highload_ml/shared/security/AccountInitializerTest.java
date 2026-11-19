package ru.itmo.highload_ml.shared.security;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import ru.itmo.highload_ml.project.model.*;
import ru.itmo.highload_ml.project.repository.UserRepository;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class AccountInitializerTest {
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final UserRepository users = mock(UserRepository.class);
    final org.springframework.security.crypto.password.PasswordEncoder passwords = PasswordEncoderFactories.createDelegatingPasswordEncoder();
    final AccountInitializer initializer = new AccountInitializer(jdbc, users, passwords);
    @Test void createsOnlyOnEmptyDatabaseUnderLock() {
        initializer.initialize("first", "password123", false);
        var order = inOrder(jdbc, users);
        order.verify(jdbc).execute("LOCK TABLE users IN EXCLUSIVE MODE");
        order.verify(users).count();
        var saved = org.mockito.ArgumentCaptor.forClass(User.class);
        order.verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(UserRole.SUPERVISOR);
        assertThat(passwords.matches("password123", saved.getValue().getPasswordHash())).isTrue();
        when(users.count()).thenReturn(1L);
        initializer.initialize(null, null, false);
        verify(users, times(1)).saveAndFlush(any());
    }
    @Test void recoveryRequiresExplicitExistingAccountAndHashesNewPassword() {
        var old = new User("old", "123", UserRole.ML_ENGINEER);
        org.springframework.test.util.ReflectionTestUtils.setField(old,"passwordResetRequired",true);
        when(users.findByNickname("old")).thenReturn(Optional.of(old));
        initializer.initialize("old", "new-password", true);
        assertThat(old.getRole()).isEqualTo(UserRole.SUPERVISOR);
        assertThat(old.isPasswordResetRequired()).isFalse();
        assertThat(passwords.matches("new-password", old.getPasswordHash())).isTrue();
        assertThatThrownBy(() -> initializer.initialize("missing","new-password",true)).isInstanceOf(IllegalArgumentException.class);
        verify(users, never()).saveAndFlush(any());
    }
    @Test void rejectsInvalidBootstrapSecrets() {
        assertThatThrownBy(() -> initializer.initialize("ok-user","short",false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> initializer.initialize("has spaces","password123",false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> initializer.initialize(null,"password123",false)).isInstanceOf(IllegalArgumentException.class);
        verify(users, never()).saveAndFlush(any());
    }
    @Test void runnerRequiresOfflineModeAndClosesContext() {
        var environment = new org.springframework.mock.env.MockEnvironment();
        var context = mock(org.springframework.context.ConfigurableApplicationContext.class);
        var service = mock(AccountInitializer.class);
        var runner = new AccountInitializationRunner(service,environment,context);
        assertThatThrownBy(() -> runner.run(null)).isInstanceOf(IllegalStateException.class);
        environment.withProperty("spring.main.web-application-type","none")
                .withProperty("BOOTSTRAP_NICKNAME","first").withProperty("BOOTSTRAP_PASSWORD","password123");
        runner.run(null);
        verify(service).initialize("first","password123",false);
        environment.setActiveProfiles("recover-supervisor");
        runner.run(null);
        verify(service).initialize("first","password123",true);
        verify(context,times(2)).close();
    }
}
