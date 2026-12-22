package com.company.logicstic.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.controller.cost.AccessorialController;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LarkUserMappingRepository;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@SpringBootTest(properties = {"spring.config.import=", "app.lark.jwt-secret="})
@ActiveProfiles("nodb")
class NoDbProfileTest {
    @Autowired
    ApplicationContext beans;

    @Autowired
    WebApplicationContext web;

    @Autowired
    RequestMappingHandlerMapping mappings;

    @Test
    void startsWithoutDatabaseRepositoriesFlywayOrSigningKey() throws Exception {
        assertTrue(beans.getBeansOfType(DataSource.class).isEmpty());
        assertTrue(beans.getBeansOfType(Flyway.class).isEmpty());
        assertTrue(beans.getBeansOfType(EmployeeRepository.class).isEmpty());
        assertTrue(beans.getBeansOfType(LarkUserMappingRepository.class).isEmpty());
        var mvc =
                MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        mvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.database").value("disabled"));
        mvc.perform(get("/health/live"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/health/ready"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.database").value("disabled"));
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/api/payments")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/lark/authorize"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("LARK_DISABLED"));
    }

    @Test
    void excludesAccessorialRoutesWhenDatabaseIsDisabled() {
        assertTrue(beans.getBeansOfType(AccessorialController.class).isEmpty());
        assertEquals(0, routeCount(RequestMethod.POST, "/api/loads/{loadId}/accessorials"));
        assertEquals(0, routeCount(RequestMethod.PUT, "/api/accessorial-charges/{id}/approve"));
    }

    private long routeCount(RequestMethod method, String path) {
        return mappings.getHandlerMethods().keySet().stream()
                .filter(mapping -> mapping.getPatternValues().contains(path))
                .filter(mapping -> mapping.getMethodsCondition().getMethods().contains(method))
                .count();
    }
}
