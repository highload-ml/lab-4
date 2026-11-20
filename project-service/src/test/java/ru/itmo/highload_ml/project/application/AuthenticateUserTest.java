package ru.itmo.highload_ml.project.application;

import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ru.itmo.highload_ml.project.model.UserRole;
import static org.assertj.core.api.Assertions.assertThat;

class AuthenticateUserTest {
    @Test
    void unknownAndResetAccountsUseTheDummyHashEvenWhenItMatches() {
        var identity = new AuthenticateUser.Identity(UUID.randomUUID(), UserRole.REVIEWER);
        var resetAccount = new AuthenticateUser.Account(identity, "stored-hash", true);
        var hashes = new ArrayList<String>();
        var login = new AuthenticateUser(
                nickname -> nickname.equals("legacy") ? Optional.of(resetAccount) : Optional.empty(),
                (password, hash) -> { hashes.add(hash); return true; },
                "dummy-hash");

        assertThat(login.verify("legacy", "password")).isEmpty();
        assertThat(login.verify("unknown", "password")).isEmpty();
        assertThat(hashes).containsExactly("dummy-hash", "dummy-hash");
    }
}
