package ru.itmo.highload_ml.project.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.itmo.highload_ml.project.exception.ProjectNotFoundException;
import ru.itmo.highload_ml.project.application.ProjectAccess.Directory;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectAccessServiceTest {

    @Mock
    private Directory projectRepository;

    @InjectMocks
    private ProjectAccessService accessService;

    private final UUID projectId = UUID.randomUUID();

    @Test
    void passesForExistingProject() {
        when(projectRepository.exists(projectId)).thenReturn(true);
        assertThatCode(() -> accessService.requireExists(projectId)).doesNotThrowAnyException();
    }

    @Test
    void rejectsUnknownProject() {
        when(projectRepository.exists(projectId)).thenReturn(false);
        assertThatThrownBy(() -> accessService.requireExists(projectId)).isInstanceOf(ProjectNotFoundException.class);
    }
}
