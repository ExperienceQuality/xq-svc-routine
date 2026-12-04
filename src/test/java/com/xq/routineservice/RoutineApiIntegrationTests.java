package com.xq.routineservice;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@Testcontainers
@ActiveProfiles("integration")
class RoutineApiIntegrationTests {
    private static final String XQ_DB_IMAGE = loadXqDbImage();
    private static final String APP_USER = "routine_app";
    private static final String APP_PASSWORD = "routine_app_test";
    private static final String APP_DATABASE = "xq";

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(
                    DockerImageName.parse(XQ_DB_IMAGE).asCompatibleSubstituteFor("postgres"))
            // Image init creates role routine_app; POSTGRES_USER=routine_app would conflict.
            // Keep Testcontainers default bootstrap user; withPassword sets POSTGRES_PASSWORD.
            .withDatabaseName(APP_DATABASE)
            .withPassword(APP_PASSWORD)
            .withEnv("POSTGRES_PASSWORD", APP_PASSWORD);

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () -> "jdbc:postgresql://%s:%d/%s"
                        .formatted(postgres.getHost(), postgres.getFirstMappedPort(), APP_DATABASE));
        registry.add("spring.datasource.username", () -> APP_USER);
        registry.add("spring.datasource.password", () -> APP_PASSWORD);
        registry.add("spring.datasource.hikari.schema", () -> "routine");
    }

    @Autowired WebApplicationContext context;
    @Autowired JdbcClient jdbc;
    private MockMvc mvc;

    @BeforeEach
    void cleanDatabase() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        // routine_app has DELETE, not TRUNCATE, on xq-db tables.
        jdbc.sql("delete from routine.routine_session_exercises").update();
        jdbc.sql("delete from routine.routine_sessions").update();
        jdbc.sql("delete from routine.routines").update();
    }

    @Test
    void createsRoutine() throws Exception {
        mvc.perform(post("/api/v1/routines")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"name":"Push Day","notes":"Chest and triceps"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Push Day"))
                .andExpect(jsonPath("$.notes").value("Chest and triceps"))
                .andExpect(jsonPath("$.sessions.length()").value(0))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void getsRoutineById() throws Exception {
        String location = mvc.perform(post("/api/v1/routines")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"name":"Pull Day","notes":null}
                                """))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getHeader("Location");

        mvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Pull Day"))
                .andExpect(jsonPath("$.sessions.length()").value(0));
    }

    private static String loadXqDbImage() {
        try (InputStream in = RoutineApiIntegrationTests.class.getResourceAsStream("/xq-db.properties")) {
            if (in == null) {
                throw new IllegalStateException("classpath:/xq-db.properties not found");
            }
            Properties properties = new Properties();
            properties.load(in);
            String image = properties.getProperty("xq.db.postgres.image");
            if (image == null || image.isBlank()) {
                throw new IllegalStateException("xq.db.postgres.image missing from xq-db.properties");
            }
            return image.trim();
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to load xq-db.properties", ex);
        }
    }
}
