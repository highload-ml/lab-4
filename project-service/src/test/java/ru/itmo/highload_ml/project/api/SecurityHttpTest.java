package ru.itmo.highload_ml.project.api;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import ru.itmo.highload_ml.TestTokens;
import ru.itmo.highload_ml.project.api.internal.InternalProjectController;
import ru.itmo.highload_ml.project.mapper.UserMapper;
import ru.itmo.highload_ml.project.model.*;
import ru.itmo.highload_ml.project.repository.*;
import ru.itmo.highload_ml.project.service.*;
import ru.itmo.highload_ml.shared.security.*;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({AuthController.class, UserController.class, InternalProjectController.class})
@Import({SecurityConfig.class, SigningConfig.class, PasswordConfig.class, CurrentUser.class,
        AuthService.class, UserService.class, UserMapper.class, JpaUserStore.class, JpaProjectDirectory.class, ProjectAccessService.class, InternalProjectService.class,
        ru.itmo.highload_ml.project.api.Pagination.class})
class SecurityHttpTest {
    @Autowired MockMvc mvc;
    @Autowired PasswordEncoder passwords;
    @Autowired UserService service;
    @MockitoBean UserRepository users;
    @MockitoBean ProjectRepository projects;
    @MockitoBean ProjectMembershipRepository memberships;
    @MockitoBean ExperimentRepository experiments;
    final UUID id = UUID.randomUUID();
    final UUID project = UUID.randomUUID();
    User user;
    @BeforeEach void setup() {
        user = new User("engineer", passwords.encode("password123"), UserRole.ML_ENGINEER);
        ReflectionTestUtils.setField(user, "id", id);
        when(users.findByNickname("engineer")).thenReturn(Optional.of(user));
        when(users.findById(id)).thenReturn(Optional.of(user));
        when(projects.existsById(project)).thenReturn(true);
    }
    String bearer(String role) { return "Bearer " + TestTokens.token(id, role); }
    @Test void loginIssuesUsableTokenAndRejectsUnknownOrLegacyCredentials() throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login").contentType("application/json")
                        .content("{\"nickname\":\"engineer\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn().getResponse().getContentAsString();
        String token = new tools.jackson.databind.ObjectMapper().readTree(response).get("accessToken").asString();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString())).andExpect(jsonPath("$.passwordHash").doesNotExist());
        for (String name : List.of("engineer", "missing"))
            mvc.perform(post("/api/v1/auth/login").contentType("application/json").content("{\"nickname\":\""+name+"\",\"password\":\"wrong\"}"))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("Invalid credentials"));
        ReflectionTestUtils.setField(user, "passwordResetRequired", true);
        mvc.perform(post("/api/v1/auth/login").contentType("application/json").content("{\"nickname\":\"engineer\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized());
    }
    @Test void jwtValidationAndAnonymousRequests() throws Exception {
        mvc.perform(get("/api/v1/auth/me").header("X-Role", "SUPERVISOR")).andExpect(status().isUnauthorized());
        for (String token : List.of("invalid", TestTokens.token(id,"ML_ENGINEER","bad","highload-ml-api",Instant.now().plusSeconds(60)),
                TestTokens.token(id,"ML_ENGINEER","highload-ml","bad",Instant.now().plusSeconds(60)),
                TestTokens.token(id,"ML_ENGINEER","highload-ml","highload-ml-api",Instant.now().minusSeconds(60))))
            mvc.perform(get("/api/v1/auth/me").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
        String[] parts = TestTokens.token(id, "SUPERVISOR").split("\\.");
        parts[2] = (parts[2].startsWith("A") ? "B" : "A") + parts[2].substring(1);
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer "+String.join(".",parts))).andExpect(status().isUnauthorized());
    }
    @Test void serviceProxyAndHttpBothDenyPrivilegeEscalation() throws Exception {
        assertThatThrownBy(() -> service.delete(id)).isInstanceOf(org.springframework.security.core.AuthenticationException.class);
        for (String role : List.of("ML_ENGINEER", "REVIEWER")) {
            mvc.perform(post("/api/v1/users").header("Authorization",bearer(role)).contentType("application/json")
                    .content("{\"nickname\":\"new-user\",\"password\":\"password123\",\"role\":\"SUPERVISOR\"}")).andExpect(status().isForbidden());
            mvc.perform(put("/api/v1/users/"+id).header("Authorization",bearer(role)).contentType("application/json")
                    .content("{\"nickname\":\"engineer\",\"role\":\"SUPERVISOR\"}")).andExpect(status().isForbidden());
            mvc.perform(delete("/api/v1/users/"+id).header("Authorization",bearer(role))).andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/users/"+UUID.randomUUID()).header("Authorization",bearer(role))).andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/users/"+id+"/reset-password").header("Authorization",bearer(role)).contentType("application/json")
                    .content("{\"password\":\"new-password\"}")).andExpect(status().isForbidden());
        }
        verify(users, never()).delete(any());
        mvc.perform(post("/api/v1/users/"+id+"/reset-password").header("Authorization",bearer("SUPERVISOR")).contentType("application/json")
                .content("{\"password\":\"new-password\"}")).andExpect(status().isNoContent());
        assertThat(passwords.matches("new-password",user.getPasswordHash())).isTrue();
        mvc.perform(post("/api/v1/users/"+id+"/reset-password").header("Authorization",bearer("SUPERVISOR")).contentType("application/json")
                .content("{\"password\":\""+"я".repeat(37)+"\"}")).andExpect(status().isBadRequest());
    }
    @Test void internalEndpointsCheckCurrentMembershipAndTargetUser() throws Exception {
        when(memberships.findById(any())).thenReturn(Optional.empty());
        mvc.perform(get("/internal/projects/"+project).header("Authorization",bearer("ML_ENGINEER"))).andExpect(status().isForbidden());
        mvc.perform(get("/internal/projects/"+UUID.randomUUID()).header("Authorization",bearer("ML_ENGINEER"))).andExpect(status().isNotFound());
        mvc.perform(get("/internal/projects/"+project+"/access?permission=WRITE").header("Authorization",bearer("SUPERVISOR"))).andExpect(status().isNoContent());
        var p = new Project("project", null); ReflectionTestUtils.setField(p,"id",project);
        when(memberships.findById(any())).thenReturn(Optional.of(new ProjectMembership(p,user,ProjectRole.VIEWER)));
        mvc.perform(get("/internal/projects/"+project).header("Authorization",bearer("ML_ENGINEER"))).andExpect(status().isOk());
        mvc.perform(get("/internal/projects/"+project+"/access?permission=WRITE").header("Authorization",bearer("ML_ENGINEER"))).andExpect(status().isForbidden());
        mvc.perform(get("/internal/projects/"+project+"/members/"+UUID.randomUUID()).header("Authorization",bearer("ML_ENGINEER"))).andExpect(status().isForbidden());
    }
}
