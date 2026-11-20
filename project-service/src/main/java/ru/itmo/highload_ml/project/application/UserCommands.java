package ru.itmo.highload_ml.project.application;

import java.util.UUID;
import java.util.function.UnaryOperator;
import ru.itmo.highload_ml.project.exception.NicknameAlreadyTakenException;
import ru.itmo.highload_ml.project.exception.UserHasMembershipsException;
import ru.itmo.highload_ml.project.model.UserRole;

public record UserCommands<U extends UserCommands.Account>(Store<U> store, UnaryOperator<String> encode) {
    public interface Account {
        String getNickname();
        void setNickname(String name);
        void setRole(UserRole role);
        void resetPassword(String hash);
    }

    public interface Store<U> {
        U load(UUID id);
        boolean nicknameTaken(String nickname);
        U insert(String nickname, String hash, UserRole role);
        void saveChanges(String nickname);
        boolean hasMemberships(UUID id);
        void delete(U account);
    }

    public U create(String nickname, String password, UserRole role) {
        requireAvailable(nickname);
        return store.insert(nickname, encode.apply(password), role);
    }

    public U update(UUID id, String nickname, UserRole role) {
        U account = store.load(id);
        if (!account.getNickname().equals(nickname)) {
            requireAvailable(nickname);
            account.setNickname(nickname);
        }
        account.setRole(role);
        store.saveChanges(nickname);
        return account;
    }

    public void delete(UUID id) {
        U account = store.load(id);
        if (store.hasMemberships(id)) throw new UserHasMembershipsException(id);
        store.delete(account);
    }

    public void resetPassword(UUID id, String password) {
        if (!PasswordPolicy.valid(password)) throw new IllegalArgumentException("Invalid password length");
        store.load(id).resetPassword(encode.apply(password));
    }

    private void requireAvailable(String nickname) {
        if (store.nicknameTaken(nickname)) throw new NicknameAlreadyTakenException(nickname);
    }
}
