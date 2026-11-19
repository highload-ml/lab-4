package ru.itmo.highload_ml.project.application;

import java.util.Optional;
import java.util.UUID;
import ru.itmo.highload_ml.project.model.UserRole;

public final class AuthenticateUser {
    private final Accounts accounts;
    private final Passwords passwords;
    private final String dummyHash;

    public AuthenticateUser(Accounts accounts, Passwords passwords, String dummyHash) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.dummyHash = dummyHash;
    }

    public interface Accounts { Optional<Account> find(String nickname); }
    public interface Passwords { boolean matches(String password, String hash); }
    public record Identity(UUID id, UserRole role) {}
    public record Account(Identity identity, String hash, boolean resetRequired) {
        @Override public String toString() { return "Account[redacted]"; }
    }

    public Optional<Identity> verify(String nickname, String password) {
        var eligible = accounts.find(nickname).filter(account -> !account.resetRequired());
        String hash = eligible.isPresent() ? eligible.get().hash() : dummyHash;
        if (!passwords.matches(password, hash)) return Optional.empty();
        return eligible.map(Account::identity);
    }
}
