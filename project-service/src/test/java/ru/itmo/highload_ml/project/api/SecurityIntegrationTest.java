package ru.itmo.highload_ml.project.api;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ru.itmo.highload_ml.BaseIntegrationTest;
import ru.itmo.highload_ml.TestTokens;
import ru.itmo.highload_ml.project.model.*;
import ru.itmo.highload_ml.project.repository.*;
import ru.itmo.highload_ml.shared.security.AccountInitializer;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class SecurityIntegrationTest extends BaseIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMembershipRepository memberships;
    @Autowired PasswordEncoder passwords;
    @Autowired AccountInitializer initializer;
    User supervisor, engineer, reviewer, outsider;
    Project project;

    @BeforeEach void seed() {
        jdbc.execute("TRUNCATE TABLE experiment_tags, experiments, tags, project_memberships, projects, users");
        supervisor = users.saveAndFlush(new User("supervisor", passwords.encode("password123"), UserRole.SUPERVISOR));
        engineer = users.saveAndFlush(new User("engineer", passwords.encode("password123"), UserRole.ML_ENGINEER));
        reviewer = users.saveAndFlush(new User("reviewer", passwords.encode("password123"), UserRole.REVIEWER));
        outsider = users.saveAndFlush(new User("outsider", passwords.encode("password123"), UserRole.ML_ENGINEER));
        project = projects.saveAndFlush(new Project("visible", null));
        memberships.saveAndFlush(new ProjectMembership(project, engineer, ProjectRole.OWNER));
        memberships.saveAndFlush(new ProjectMembership(project, reviewer, ProjectRole.EDITOR));
    }
    MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, User user) {
        return request.header("Authorization", "Bearer " + TestTokens.token(user.getId(), user.getRole().name()));
    }
    MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType("application/json").content(body);
    }
    @Test void loginAndMeNeverExposeSecrets() throws Exception {
        String response = mvc.perform(json(post("/api/v1/auth/login"), "{\"nickname\":\"engineer\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.expiresIn").value(900)).andReturn().getResponse().getContentAsString();
        String token = new tools.jackson.databind.ObjectMapper().readTree(response).get("accessToken").asString();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(engineer.getId().toString()))
                .andExpect(jsonPath("$.password").doesNotExist()).andExpect(jsonPath("$.passwordHash").doesNotExist());
        for (String name : List.of("engineer", "missing")) {
            mvc.perform(json(post("/api/v1/auth/login"), "{\"nickname\":\"" + name + "\",\"password\":\"wrong\"}"))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("Invalid credentials"));
        }
        jdbc.update("UPDATE users SET password_reset_required=true, password_hash='!reset-required!' WHERE id=?", engineer.getId());
        mvc.perform(json(post("/api/v1/auth/login"), "{\"nickname\":\"engineer\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized());
    }
    @Test void onlySupervisorManagesUsersAndPasswordsAreSalted() throws Exception {
        String body = "{\"nickname\":\"created\",\"password\":\"password123\",\"role\":\"ML_ENGINEER\"}";
        mvc.perform(as(json(post("/api/v1/users"), body), engineer)).andExpect(status().isForbidden());
        mvc.perform(as(json(post("/api/v1/users"), body), supervisor)).andExpect(status().isCreated());
        User created = users.findByNickname("created").orElseThrow();
        assertThat(passwords.matches("password123", created.getPasswordHash())).isTrue();
        assertThat(created.getPasswordHash()).isNotEqualTo(engineer.getPasswordHash());
        for (User actor : List.of(engineer, reviewer)) {
            mvc.perform(as(json(put("/api/v1/users/" + actor.getId()), "{\"nickname\":\"elevated\",\"role\":\"SUPERVISOR\"}"), actor)).andExpect(status().isForbidden());
            mvc.perform(as(delete("/api/v1/users/" + created.getId()), actor)).andExpect(status().isForbidden());
            mvc.perform(as(json(post("/api/v1/users/" + created.getId() + "/reset-password"), "{\"password\":\"new-password\"}"), actor)).andExpect(status().isForbidden());
            mvc.perform(as(get("/api/v1/users"), actor)).andExpect(status().isForbidden());
            mvc.perform(as(get("/api/v1/users/" + created.getId()), actor)).andExpect(status().isForbidden());
        }
        mvc.perform(as(json(post("/api/v1/users/" + created.getId() + "/reset-password"), "{\"password\":\"new-password\"}"), supervisor)).andExpect(status().isNoContent());
        assertThat(passwords.matches("new-password", users.findById(created.getId()).orElseThrow().getPasswordHash())).isTrue();
        mvc.perform(as(json(post("/api/v1/users"), body.replace("created", "unicode").replace("password123", "я".repeat(37))), supervisor))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.validationErrors.password").exists());
    }
    @Test void verifiesRealJwtClaimsAndRejectsForgedIdentityHeaders() throws Exception {
        mvc.perform(get("/api/v1/projects").header("X-User-Id", supervisor.getId()).header("X-Role", "SUPERVISOR"))
                .andExpect(status().isUnauthorized());
        for (String token : List.of("invalid", TestTokens.token(engineer.getId(), "ML_ENGINEER", "wrong", "highload-ml-api", Instant.now().plusSeconds(60)),
                TestTokens.token(engineer.getId(), "ML_ENGINEER", "highload-ml", "wrong", Instant.now().plusSeconds(60)),
                TestTokens.token(engineer.getId(), "ML_ENGINEER", "highload-ml", "highload-ml-api", Instant.now().minusSeconds(1)))) {
            mvc.perform(get("/api/v1/projects").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        }
        String valid = TestTokens.token(engineer.getId(), "ML_ENGINEER");
        String[] parts = valid.split("\\.");
        parts[2] = (parts[2].startsWith("A") ? "B" : "A") + parts[2].substring(1);
        mvc.perform(get("/api/v1/projects").header("Authorization", "Bearer " + String.join(".", parts))).andExpect(status().isUnauthorized());
    }
    @Test void projectPermissionsAndPaginationFollowPrincipal() throws Exception {
        projects.saveAndFlush(new Project("hidden", null));
        mvc.perform(as(get("/api/v1/projects?size=1"), engineer)).andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "1")).andExpect(jsonPath("$[0].name").value("visible"));
        mvc.perform(as(get("/api/v1/projects"), supervisor)).andExpect(header().string("X-Total-Count", "2"));
        mvc.perform(as(get("/api/v1/projects"), outsider)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(as(get("/api/v1/projects/" + project.getId()), outsider)).andExpect(status().isForbidden());
        mvc.perform(as(get("/api/v1/projects/" + UUID.randomUUID()), engineer)).andExpect(status().isNotFound());
        mvc.perform(as(json(post("/api/v1/projects"), "{\"name\":\"forbidden\"}"), reviewer)).andExpect(status().isForbidden());
        mvc.perform(as(json(post("/api/v1/projects"), "{\"name\":\"owned\",\"ownerId\":\""+supervisor.getId()+"\"}"), engineer)).andExpect(status().isCreated());
        var owned = projects.findAll().stream().filter(p -> p.getName().equals("owned")).findFirst().orElseThrow();
        assertThat(memberships.findById(new ProjectMembershipId(owned.getId(), engineer.getId()))).isPresent();
        assertThat(memberships.findById(new ProjectMembershipId(owned.getId(), supervisor.getId()))).isEmpty();
    }
    @Test void permissionMatrixAndMembershipChangesTakeEffectImmediately() throws Exception {
        for (ProjectRole projectRole : ProjectRole.values()) {
            jdbc.update("UPDATE project_memberships SET role=? WHERE project_id=? AND user_id=?", projectRole.name(), project.getId(), engineer.getId());
            for (String permission : List.of("READ", "WRITE", "MANAGE", "REVIEW")) {
                boolean allowed = permission.equals("READ") || permission.equals("WRITE") && projectRole != ProjectRole.VIEWER
                        || permission.equals("MANAGE") && projectRole == ProjectRole.OWNER;
                mvc.perform(as(get("/internal/projects/" + project.getId() + "/access?permission=" + permission), engineer))
                        .andExpect(status().is(allowed ? 204 : 403));
            }
        }
        mvc.perform(as(get("/internal/projects/" + project.getId() + "/access?permission=REVIEW"), reviewer)).andExpect(status().isNoContent());
        mvc.perform(as(get("/internal/projects/" + project.getId() + "/access?permission=WRITE"), reviewer)).andExpect(status().isForbidden());
        mvc.perform(as(get("/internal/projects/" + project.getId() + "/members/" + reviewer.getId()), engineer)).andExpect(status().isForbidden());
        for (String permission : List.of("READ", "WRITE", "MANAGE", "REVIEW"))
            mvc.perform(as(get("/internal/projects/" + project.getId() + "/access?permission="+permission), supervisor)).andExpect(status().isNoContent());
        memberships.deleteById(new ProjectMembershipId(project.getId(), engineer.getId()));
        mvc.perform(as(get("/api/v1/projects/" + project.getId()), engineer)).andExpect(status().isForbidden());
    }
    @Test void nestedResourcesTagsAndMembershipMutationsEnforceRoles() throws Exception {
        String experiments = "/api/v1/projects/" + project.getId() + "/experiments";
        mvc.perform(as(json(post(experiments), "{\"name\":\"denied\"}"), reviewer)).andExpect(status().isForbidden());
        String location = mvc.perform(as(json(post(experiments), "{\"name\":\"allowed\"}"), engineer))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");
        mvc.perform(as(get(location), reviewer)).andExpect(status().isOk());
        mvc.perform(as(get(location), outsider)).andExpect(status().isForbidden());
        String id = location.substring(location.lastIndexOf('/')+1);
        mvc.perform(as(get("/internal/experiments/" + id), outsider)).andExpect(status().isForbidden());
        mvc.perform(as(get("/internal/experiments/" + id), reviewer)).andExpect(status().isOk());
        mvc.perform(as(json(post("/api/v1/tags"), "{\"name\":\"tag\"}"), reviewer)).andExpect(status().isForbidden());
        mvc.perform(as(json(post("/api/v1/tags"), "{\"name\":\"tag\"}"), engineer)).andExpect(status().isCreated());
        String members = "/api/v1/projects/" + project.getId() + "/members/";
        mvc.perform(as(delete(members + engineer.getId()), engineer)).andExpect(status().isUnprocessableEntity());
        mvc.perform(as(delete(members + engineer.getId()), reviewer)).andExpect(status().isForbidden());
    }
    @Test void bootstrapIsIdempotentAndRecoveryResetsLegacyAccount() {
        initializer.initialize("ignored", "password123", false);
        assertThat(users.count()).isEqualTo(4);
        jdbc.update("UPDATE users SET password_reset_required=true, password_hash='!reset-required!' WHERE id=?", engineer.getId());
        initializer.initialize("engineer", "recovered-password", true);
        User recovered = users.findById(engineer.getId()).orElseThrow();
        assertThat(recovered.getRole()).isEqualTo(UserRole.SUPERVISOR);
        assertThat(recovered.isPasswordResetRequired()).isFalse();
        assertThat(passwords.matches("recovered-password", recovered.getPasswordHash())).isTrue();
        jdbc.execute("TRUNCATE TABLE experiment_tags, experiments, tags, project_memberships, projects, users");
        initializer.initialize("first", "first-password", false);
        initializer.initialize("second", "second-password", false);
        assertThat(users.count()).isEqualTo(1);
        assertThat(users.findByNickname("first").orElseThrow().getRole()).isEqualTo(UserRole.SUPERVISOR);
    }
}
