package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** PostgreSQL-backed authentication and persistence checks for the notification API. */
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.flyway.enabled=true",
        "spring.flyway.locations=classpath:db/migration/tenant",
        "app.tenancy.enabled=false",
        "app.lark.base.enabled=false"
})
class MessagingAuthorizationPostgresTest {

    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer("postgres:16-alpine")
            .withDatabaseName("messaging_authorization_test");

    static {
        DATABASE.start();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", DATABASE::getJdbcUrl);
        properties.add("spring.datasource.username", DATABASE::getUsername);
        properties.add("spring.datasource.password", DATABASE::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private WebApplicationContext web;

    @AfterAll
    static void stopDatabase() {
        DATABASE.stop();
    }

    @BeforeEach
    void seedDisposableNotifications() {
        jdbc.update("delete from notifications");
        jdbc.update("insert into notifications(id,title,message,is_read,created_date) values (?,?,?,?,now())",
                UUID.fromString("90000000-0000-0000-0000-000000000001"), "Dispatch update", "A test message", false);
        jdbc.update("insert into notifications(id,title,message,is_read,created_date) values (?,?,?,?,now())",
                UUID.fromString("90000000-0000-0000-0000-000000000002"), "Invoice update", "Another test message", false);
    }

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
    }

    @Test
    void anonymousCannotListNotifications() throws Exception {
        mvc().perform(get("/api/notifications").header("X-Request-Id", "messaging-anon-list"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.meta.requestId").value("messaging-anon-list"));
    }

    @Test
    void anonymousCannotReadNotificationById() throws Exception {
        mvc().perform(get("/api/notifications/90000000-0000-0000-0000-000000000001"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void anonymousCannotMarkNotificationsAsRead() throws Exception {
        mvc().perform(post("/api/notifications/mark-all-read"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        assertEquals(2, jdbc.queryForObject("select count(*) from notifications where not is_read", Integer.class));
    }

    @Test
    void authenticatedUserCanListPersistedNotifications() throws Exception {
        mvc().perform(get("/api/notifications").with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(2));
    }

    @Test
    void authenticatedUserCanReadNotificationDetails() throws Exception {
        mvc().perform(get("/api/notifications/90000000-0000-0000-0000-000000000001")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Dispatch update"))
                .andExpect(jsonPath("$.data.isRead").value(false));
    }

    @Test
    void authenticatedUserCanMarkNotificationsReadInPostgres() throws Exception {
        mvc().perform(post("/api/notifications/mark-all-read").with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(2));
        assertEquals(2, jdbc.queryForObject("select count(*) from notifications where is_read", Integer.class));
    }
}
