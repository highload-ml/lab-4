package ru.itmo.highload_ml.project.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import ru.itmo.highload_ml.project.ProjectModuleIntegrationTest;
import ru.itmo.highload_ml.project.model.Project;
import ru.itmo.highload_ml.project.model.ProjectMembership;
import ru.itmo.highload_ml.project.model.ProjectMembershipId;
import ru.itmo.highload_ml.project.model.ProjectRole;
import ru.itmo.highload_ml.project.model.User;
import ru.itmo.highload_ml.project.model.UserRole;
import ru.itmo.highload_ml.project.repository.ProjectMembershipRepository;
import ru.itmo.highload_ml.project.repository.ProjectRepository;
import ru.itmo.highload_ml.project.repository.UserRepository;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@org.springframework.test.context.TestPropertySource(properties = "app.pagination.max-page-size=100")
class ProjectControllerIntegrationTest extends ProjectModuleIntegrationTest {

    private static final String PROJECTS = "/api/v1/projects";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectMembershipRepository membershipRepository;

    @Test
    void createReturns201WithLocation() throws Exception {
        User owner = createOwner();
        String location = perform(mockMvc, post(PROJECTS).contentType(MediaType.APPLICATION_JSON)
                        .content(createProjectJson("fraud", "Fraud models", owner.getId())))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern(".*/api/v1/projects/[0-9a-f-]{36}$")))
                .andExpect(jsonPath("$.name").value("fraud"))
                .andExpect(jsonPath("$.description").value("Fraud models"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andReturn().getResponse().getHeader("Location");

        assertThat(location).isNotNull();
        UUID projectId = UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
        ProjectMembership membership = membershipRepository.findById(new ProjectMembershipId(projectId, owner.getId()))
                .orElseThrow();
        assertThat(membership.getRole()).isEqualTo(ProjectRole.OWNER);
        assertThat(membershipRepository.countByIdProjectIdAndRole(projectId, ProjectRole.OWNER)).isEqualTo(1);
    }

    @Test
    void createWithDuplicateNameReturns409() throws Exception {
        createProject("fraud");
        User owner = createOwner();

        perform(mockMvc, post(PROJECTS).contentType(MediaType.APPLICATION_JSON)
                        .content(createProjectJson("fraud", null, owner.getId())))
                .andExpect(status().isConflict());
        assertThat(membershipRepository.existsByIdUserId(owner.getId())).isFalse();
    }

    @Test
    void createWithBlankNameReturns400() throws Exception {
        User owner = createOwner();
        perform(mockMvc, post(PROJECTS).contentType(MediaType.APPLICATION_JSON)
                        .content(createProjectJson(" ", null, owner.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.name").exists());
    }

    @Test
    void createWithTooLongDescriptionReturns400() throws Exception {
        User owner = createOwner();
        perform(mockMvc, post(PROJECTS).contentType(MediaType.APPLICATION_JSON)
                        .content(createProjectJson("fraud", "x".repeat(1001), owner.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.description").exists());
    }

    @Test
    void createWithoutOwnerIdUsesPrincipal() throws Exception {
        createOwner();
        perform(mockMvc, post(PROJECTS).contentType(MediaType.APPLICATION_JSON)
                        .content(projectJson("fraud", null)))
                .andExpect(status().isCreated());
        assertThat(projectRepository.count()).isEqualTo(1);
    }

    @Test
    void createWithUnknownOwnerReturns404WithoutProject() throws Exception {
        perform(mockMvc, post(PROJECTS).contentType(MediaType.APPLICATION_JSON)
                        .content(createProjectJson("fraud", null, UUID.randomUUID())))
                .andExpect(status().isNotFound());
        assertThat(projectRepository.count()).isZero();
    }

    @Test
    void getUnknownProjectReturns404() throws Exception {
        perform(mockMvc, get(PROJECTS + "/" + UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void listReturnsPageWithTotalCountHeader() throws Exception {
        for (int i = 0; i < 3; i++) {
            createProject("p" + i);
        }

        perform(mockMvc, get(PROJECTS).param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "3"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("p2"));
    }

    @Test
    void listCapsPageSizeAtFifty() throws Exception {
        for (int i = 0; i < 51; i++) {
            projectRepository.save(new Project("p" + i, null));
        }

        perform(mockMvc, get(PROJECTS).param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "51"))
                .andExpect(jsonPath("$", hasSize(50)));
    }

    @Test
    void updateChangesProject() throws Exception {
        String location = createProject("fraud");

        perform(mockMvc, put(location).contentType(MediaType.APPLICATION_JSON).content(projectJson("fraud-v2", "new")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("fraud-v2"))
                .andExpect(jsonPath("$.description").value("new"));
    }

    @Test
    void updateToTakenNameReturns409() throws Exception {
        createProject("fraud");
        String other = createProject("churn");

        perform(mockMvc, put(other).contentType(MediaType.APPLICATION_JSON).content(projectJson("fraud", null)))
                .andExpect(status().isConflict());
    }

    @Test
    void deleteRemovesProjectAndItsMemberships() throws Exception {
        Project project = projectRepository.save(new Project("fraud", null));
        User alice = userRepository.save(new User("alice", "hash", UserRole.ML_ENGINEER));
        membershipRepository.save(new ProjectMembership(project, alice, ProjectRole.OWNER));

        perform(mockMvc, delete(PROJECTS + "/" + project.getId())).andExpect(status().isNoContent());

        assertThat(projectRepository.existsById(project.getId())).isFalse();
        assertThat(membershipRepository.count()).isZero();
        assertThat(userRepository.existsById(alice.getId())).isTrue();
        perform(mockMvc, delete(PROJECTS + "/" + project.getId())).andExpect(status().isNotFound());
    }

    private String createProject(String name) throws Exception {
        User owner = createOwner();
        String location = perform(mockMvc, post(PROJECTS).contentType(MediaType.APPLICATION_JSON)
                        .content(createProjectJson(name, null, owner.getId())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        assertThat(location).isNotNull();
        return location;
    }

    private User createOwner() {
        User owner = userRepository.save(new User("owner-" + UUID.randomUUID(), "hash", UserRole.ML_ENGINEER));
        actorId = owner.getId();
        return owner;
    }

    private static String createProjectJson(String name, String description, UUID ownerId) {
        return description == null
                ? """
                {"name": "%s", "ownerId": "%s"}
                """.formatted(name, ownerId)
                : """
                {"name": "%s", "description": "%s", "ownerId": "%s"}
                """.formatted(name, description, ownerId);
    }

    private static String projectJson(String name, String description) {
        return description == null
                ? """
                {"name": "%s"}
                """.formatted(name)
                : """
                {"name": "%s", "description": "%s"}
                """.formatted(name, description);
    }
}
