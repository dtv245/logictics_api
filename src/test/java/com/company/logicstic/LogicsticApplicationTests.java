package com.company.logicstic;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.postgresql.PostgreSQLContainer;
import com.company.logicstic.controller.AccessorialChargeController;
import com.company.logicstic.controller.AccessorialController;
import org.springframework.context.ApplicationContext;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"spring.jpa.hibernate.ddl-auto=none", "spring.flyway.enabled=false"})
class LogicsticApplicationTests {
    @Autowired RequestMappingHandlerMapping mappings;
    @Autowired ApplicationContext beans;
    private static final PostgreSQLContainer DATABASE = new PostgreSQLContainer("postgres:16-alpine")
            .withDatabaseName("context_test");

    static {
        DATABASE.start();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", DATABASE::getJdbcUrl);
        properties.add("spring.datasource.username", DATABASE::getUsername);
        properties.add("spring.datasource.password", DATABASE::getPassword);
    }

    @AfterAll
    static void stopDatabase() {
        DATABASE.stop();
    }

    @Test
    void contextLoads() {
    }

    @Test
    void accessorialRoutesHaveOneRegisteredOwner() {
        assertTrue(beans.getBeansOfType(AccessorialChargeController.class).isEmpty());
        assertEquals(1, routeCount(RequestMethod.POST, "/api/loads/{loadId}/accessorials"));
        assertEquals(1, routeCount(RequestMethod.PUT, "/api/accessorial-charges/{id}/approve"));
        assertTrue(hasCanonicalOwner(RequestMethod.POST, "/api/loads/{loadId}/accessorials"));
        assertTrue(hasCanonicalOwner(RequestMethod.PUT, "/api/accessorial-charges/{id}/approve"));
    }

    private long routeCount(RequestMethod method, String path) {
        return mappings.getHandlerMethods().entrySet().stream()
                .filter(entry -> entry.getKey().getPatternValues().contains(path))
                .filter(entry -> entry.getKey().getMethodsCondition().getMethods().contains(method))
                .count();
    }

    private boolean hasCanonicalOwner(RequestMethod method, String path) {
        return mappings.getHandlerMethods().entrySet().stream()
                .filter(entry -> entry.getKey().getPatternValues().contains(path))
                .filter(entry -> entry.getKey().getMethodsCondition().getMethods().contains(method))
                .anyMatch(entry -> entry.getValue().getBeanType().equals(AccessorialController.class));
    }
}
