package ru.itmo.highload_ml.project.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import ru.itmo.highload_ml.project.ProjectModuleIntegrationTest;
import ru.itmo.highload_ml.project.model.Experiment;
import ru.itmo.highload_ml.project.model.Project;
import ru.itmo.highload_ml.project.repository.ProjectRepository;
import ru.itmo.highload_ml.project.repository.ExperimentRepository;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class InternalProjectIntegrationTest extends ProjectModuleIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ProjectRepository projects;
    @Autowired ExperimentRepository experiments;

    @Test void deletionHidesPublicDataButRetainsHistoricalInternalLookup() throws Exception {
        var project = projects.saveAndFlush(new Project("history", null));
        var experiment = experiments.saveAndFlush(new Experiment(project, "baseline", null));
        perform(mvc, get("/internal/experiments/{id}", experiment.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        perform(mvc, delete("/api/v1/projects/{p}/experiments/{e}", project.getId(), experiment.getId()))
                .andExpect(status().isNoContent());
        perform(mvc, get("/internal/experiments/{id}", experiment.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(project.getId().toString()))
                .andExpect(jsonPath("$.active").value(false));
        perform(mvc, get("/api/v1/projects/{p}/experiments/{e}", project.getId(), experiment.getId()))
                .andExpect(status().isNotFound());
        perform(mvc, get("/api/v1/projects/{p}/experiments", project.getId()))
                .andExpect(status().isOk()).andExpect(header().string("X-Total-Count", "0"))
                .andExpect(content().json("[]"));
    }
}
