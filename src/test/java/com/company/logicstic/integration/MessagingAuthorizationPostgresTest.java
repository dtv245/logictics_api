package com.company.logicstic.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.common.enums.NotificationEventType;
import com.company.logicstic.common.enums.NotificationSeverity;
import com.company.logicstic.service.system.NotificationWriter;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** PostgreSQL-backed authentication and persistence checks for the notification API. */
@SpringBootTest(
        properties = {
            "spring.config.import=",
            "spring.flyway.enabled=true",
            "spring.flyway.locations=classpath:db/migration/tenant",
            "app.tenancy.enabled=false",
            "app.lark.base.enabled=false"
        })
class MessagingAuthorizationPostgresTest {

    private static final PostgreSQLContainer DATABASE =
            new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("messaging_authorization_test");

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
    private NamedParameterJdbcTemplate namedJdbc;

    @Autowired
    private NotificationWriter notificationWriter;

    @Autowired
    private WebApplicationContext web;

    @AfterAll
    static void stopDatabase() {
        DATABASE.stop();
    }

    @BeforeEach
    void seedDisposableNotifications() {
        jdbc.update("delete from notifications");
        jdbc.update(
                "insert into notifications(id,title,message,is_read,created_date) values (?,?,?,?,now())",
                UUID.fromString("90000000-0000-0000-0000-000000000001"),
                "Dispatch update",
                "A test message",
                false);
        jdbc.update(
                "insert into notifications(id,title,message,is_read,created_date) values (?,?,?,?,now())",
                UUID.fromString("90000000-0000-0000-0000-000000000002"),
                "Invoice update",
                "Another test message",
                false);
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
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].severity").value("INFO"))
                .andExpect(jsonPath("$.data.items[0].eventType").value("GENERAL"));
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
        mvc().perform(post("/api/notifications/mark-all-read")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(2));
        assertEquals(
                2,
                jdbc.queryForObject(
                        "select count(*) from notification_reads where reader_key='principal:dispatcher'",
                        Integer.class));
    }

    @Test
    void recipientCannotListOrReadAnotherEmployeesPersonalNotification() throws Exception {
        UUID employeeA = employee("a@example.test");
        UUID employeeB = employee("b@example.test");
        UUID personalA = UUID.randomUUID();
        UUID personalB = UUID.randomUUID();
        jdbc.update(
                "insert into notifications(id,title,message,is_read,created_date,recipient_employee_id) values (?,?,?,?,now(),?)",
                personalA,
                "For A",
                "A only",
                false,
                employeeA);
        jdbc.update(
                "insert into notifications(id,title,message,is_read,created_date,recipient_employee_id) values (?,?,?,?,now(),?)",
                personalB,
                "For B",
                "B only",
                false,
                employeeB);

        mvc().perform(get("/api/notifications")
                        .with(jwt().jwt(jwt -> jwt.subject("a").claim("email", "a@example.test"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(3))
                .andExpect(
                        jsonPath("$.data.items[?(@.id=='" + personalB + "')]").isEmpty());
        mvc().perform(get("/api/notifications/" + personalB)
                        .with(jwt().jwt(jwt -> jwt.subject("a").claim("email", "a@example.test"))))
                .andExpect(status().isNotFound());
        mvc().perform(get("/api/notifications/" + personalA)
                        .with(jwt().jwt(jwt -> jwt.subject("a").claim("email", "a@example.test"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("For A"));
    }

    @Test
    void readStateIsPerUserForBroadcastNotifications() throws Exception {
        mvc().perform(post("/api/notifications/mark-all-read")
                        .with(jwt().jwt(jwt -> jwt.subject("a").claim("email", "a@example.test"))))
                .andExpect(status().isOk());
        mvc().perform(get("/api/notifications")
                        .with(jwt().jwt(jwt -> jwt.subject("a").claim("email", "a@example.test"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].isRead").value(true));
        mvc().perform(get("/api/notifications")
                        .with(jwt().jwt(jwt -> jwt.subject("b").claim("email", "b@example.test"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].isRead").value(false));
    }

    @Test
    void generatedNotificationIsIdempotentForTheSameRecipientAndDedupeKey() {
        UUID employee = employee("reminder@example.test");
        String dedupe = "driver-expiry:LICENSE:" + UUID.randomUUID() + ":2026-12-01:30";

        assertTrue(notificationWriter.create(namedJdbc, employee, "Title", "Message", dedupe));
        assertFalse(notificationWriter.create(namedJdbc, employee, "Title", "Message", dedupe));

        assertEquals(
                1, jdbc.queryForObject("select count(*) from notifications where dedupe_key=?", Integer.class, dedupe));
        assertEquals(
                "INFO/GENERAL",
                jdbc.queryForObject(
                        "select severity || '/' || event_type from notifications where dedupe_key=?",
                        String.class,
                        dedupe));
    }

    @Test
    void classifiedNotificationStoresSeverityAndEventType() {
        UUID employee = employee("classified@example.test");
        String dedupe = "driver-expiry:LICENSE:" + UUID.randomUUID() + ":2026-12-01:7";

        assertTrue(notificationWriter.create(
                namedJdbc,
                employee,
                "Title",
                "Message",
                dedupe,
                NotificationSeverity.HIGH,
                NotificationEventType.DRIVER_DOCUMENT_EXPIRY));

        assertEquals(
                "HIGH/DRIVER_DOCUMENT_EXPIRY",
                jdbc.queryForObject(
                        "select severity || '/' || event_type from notifications where dedupe_key=?",
                        String.class,
                        dedupe));
        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update("update notifications set severity='SEVERE' where dedupe_key=?", dedupe));
    }

    private UUID employee(String email) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into employees(id,email,first_name,last_name,salary_type,status,joined_date,salary_amount,salary_currency)
                values (?,?,'Messaging','Fixture','HOURLY','ACTIVE',now(),0,'USD')
                """, id, email);
        return id;
    }
}
