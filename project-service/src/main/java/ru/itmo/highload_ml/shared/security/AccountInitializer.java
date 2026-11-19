package ru.itmo.highload_ml.shared.security;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.highload_ml.project.model.*;
import ru.itmo.highload_ml.project.repository.UserRepository;

/** Used only by an explicitly enabled offline profile, never by a public endpoint. */
@Service
@RequiredArgsConstructor
public class AccountInitializer {
    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final PasswordEncoder passwords;

    @Transactional
    public void initialize(String nickname, String password, boolean recovery) {
        // Same transaction-scoped lock across processes; blocks concurrent user inserts as well.
        jdbc.execute("LOCK TABLE users IN EXCLUSIVE MODE");
        if (!recovery && users.count() != 0) return;
        if (nickname == null || !nickname.matches("[a-zA-Z0-9_.-]{3,50}") || !PasswordValidator.valid(password))
            throw new IllegalArgumentException("Valid bootstrap credentials are required");
        if (recovery) {
            var user = users.findByNickname(nickname).orElseThrow(() -> new IllegalArgumentException("Recovery account does not exist"));
            user.setRole(UserRole.SUPERVISOR);
            user.resetPassword(passwords.encode(password));
        } else {
            users.saveAndFlush(new User(nickname, passwords.encode(password), UserRole.SUPERVISOR));
        }
    }
}
