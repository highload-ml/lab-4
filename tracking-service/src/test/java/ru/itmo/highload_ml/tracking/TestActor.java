package ru.itmo.highload_ml.tracking;

import java.util.Set;
import java.util.UUID;
import ru.itmo.highload_ml.security.Actor;

public final class TestActor {
    public static final UUID USER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    public static final Actor ACTOR = new Actor(USER, Set.of("SUPERVISOR"), "Bearer " + TestTokens.token(USER, "SUPERVISOR"));
    private TestActor() { }
}
