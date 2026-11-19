package ru.itmo.highload_ml.project.repository;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import ru.itmo.highload_ml.project.application.UserCommands;
import ru.itmo.highload_ml.project.exception.NicknameAlreadyTakenException;
import ru.itmo.highload_ml.project.exception.UserNotFoundException;
import ru.itmo.highload_ml.project.model.User;
import ru.itmo.highload_ml.project.model.UserRole;

@Component
@RequiredArgsConstructor
public class JpaUserStore implements UserCommands.Store<User> {
    private final UserRepository users;
    private final ProjectMembershipRepository memberships;

    public User load(UUID id) {
        return users.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }

    public boolean nicknameTaken(String nickname) { return users.existsByNickname(nickname); }

    public User insert(String nickname, String hash, UserRole role) {
        try {
            return users.saveAndFlush(new User(nickname, hash, role));
        } catch (DataIntegrityViolationException conflict) {
            throw new NicknameAlreadyTakenException(nickname);
        }
    }

    public void saveChanges(String nickname) {
        try {
            users.flush();
        } catch (DataIntegrityViolationException conflict) {
            throw new NicknameAlreadyTakenException(nickname);
        }
    }

    public boolean hasMemberships(UUID id) { return memberships.existsByIdUserId(id); }

    public void delete(User account) { users.delete(account); }
}
