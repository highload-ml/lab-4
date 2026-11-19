package ru.itmo.highload_ml.project.service;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import ru.itmo.highload_ml.project.model.*;
import ru.itmo.highload_ml.project.repository.*;
import ru.itmo.highload_ml.shared.security.*;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class AccessMatrixTest {
    @Test void evaluatesEveryGlobalAndProjectRoleCombination() {
        for (UserRole global : UserRole.values()) for (ProjectRole projectRole : ProjectRole.values()) {
            var projects = mock(ProjectRepository.class);
            var memberships = mock(ProjectMembershipRepository.class);
            var current = mock(CurrentUser.class);
            UUID projectId = UUID.randomUUID(), userId = UUID.randomUUID();
            when(projects.existsById(projectId)).thenReturn(true);
            when(current.id()).thenReturn(userId);
            when(current.supervisor()).thenReturn(global == UserRole.SUPERVISOR);
            when(current.hasRole("ML_ENGINEER")).thenReturn(global == UserRole.ML_ENGINEER);
            when(current.hasRole("REVIEWER")).thenReturn(global == UserRole.REVIEWER);
            var project = new Project("p", null); ReflectionTestUtils.setField(project,"id",projectId);
            var user = new User("u", "hash", global); ReflectionTestUtils.setField(user,"id",userId);
            when(memberships.findById(any())).thenReturn(Optional.of(new ProjectMembership(project,user,projectRole)));
            var access = new ProjectAccessService(projects,memberships,current);
            for (var permission : ProjectAccessService.Permission.values()) {
                boolean expected = global == UserRole.SUPERVISOR || permission == ProjectAccessService.Permission.READ
                        || global == UserRole.ML_ENGINEER && permission == ProjectAccessService.Permission.MANAGE && projectRole == ProjectRole.OWNER
                        || global == UserRole.ML_ENGINEER && permission == ProjectAccessService.Permission.WRITE && projectRole != ProjectRole.VIEWER
                        || global == UserRole.REVIEWER && permission == ProjectAccessService.Permission.REVIEW && projectRole != ProjectRole.VIEWER;
                if (expected) assertThatCode(() -> access.require(projectId,permission)).doesNotThrowAnyException();
                else assertThatThrownBy(() -> access.require(projectId,permission)).isInstanceOf(AccessDeniedException.class);
            }
        }
    }
    @Test void byteLengthAndRedactedDtoStrings() {
        assertThat(PasswordValidator.valid("я".repeat(36))).isTrue();
        assertThat(PasswordValidator.valid("я".repeat(37))).isFalse();
        assertThat(PasswordValidator.valid(null)).isFalse();
        assertThat(PasswordValidator.valid("short")).isFalse();
        assertThat(new ru.itmo.highload_ml.project.api.dto.CreateUserRequest("name","secret-password",UserRole.REVIEWER).toString()).doesNotContain("secret-password");
        assertThat(new ru.itmo.highload_ml.project.api.AuthController.LoginRequest("name","secret-password").toString()).doesNotContain("secret-password");
        assertThat(new ru.itmo.highload_ml.project.api.UserController.ResetPasswordRequest("secret-password").toString()).doesNotContain("secret-password");
        assertThat(new AuthService.TokenResponse("secret-token","Bearer",900).toString()).doesNotContain("secret-token");
    }
}
