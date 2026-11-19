package ru.itmo.highload_ml.project;

import org.junit.jupiter.api.BeforeEach;
import java.util.UUID;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ru.itmo.highload_ml.TestTokens;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import ru.itmo.highload_ml.BaseIntegrationTest;

/**
 * Integration tests share one database; all tables related by foreign keys must be listed
 * in one TRUNCATE statement because PostgreSQL checks foreign keys even when child tables are empty.
 */
public abstract class ProjectModuleIntegrationTest extends BaseIntegrationTest {

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    protected UUID actorId = UUID.fromString("00000000-0000-0000-0000-000000000001");

    protected ResultActions perform(
            MockMvc mvc,
            MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + TestTokens.token(actorId, "SUPERVISOR")));
    }

    @BeforeEach
    void truncateProjectModuleTables() {
        jdbcTemplate.execute("TRUNCATE TABLE experiment_tags, experiments, tags, project_memberships, projects, users");
    }
}
