package com.company.logicstic.integration.lark.event;

import static com.company.logicstic.integration.lark.event.LarkEventTestSupport.TOKEN;
import static com.company.logicstic.integration.lark.event.LarkEventTestSupport.challenge;
import static com.company.logicstic.integration.lark.event.LarkEventTestSupport.properties;
import static com.company.logicstic.integration.lark.event.LarkEventTestSupport.security;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.config.SecurityConfig;
import com.company.logicstic.integration.lark.auth.EmployeeIdentityService;
import com.company.logicstic.integration.lark.auth.InternalTokenService;
import com.company.logicstic.integration.lark.auth.LarkAuthenticationFilter;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

class LarkEventEndpointSecurityTest {
    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class Fixtures {
        @Bean
        InternalTokenService tokens() {
            return mock(InternalTokenService.class);
        }

        @Bean
        LarkAuthenticationFilter authenticationFilter(InternalTokenService tokens) {
            return new LarkAuthenticationFilter(tokens, mock(EmployeeIdentityService.class), false, null);
        }

        @Bean
        LarkEventDispatcher dispatcher() {
            return mock(LarkEventDispatcher.class);
        }

        @Bean
        LarkEventSecurity eventSecurity() {
            return security(properties(TOKEN, ""));
        }

        @Bean
        LarkEventController controller(LarkEventSecurity security, LarkEventDispatcher dispatcher) {
            return new LarkEventController(security, dispatcher);
        }
    }

    @Test
    void onlyPostEventRouteIsPublicAndStillRequiresProviderAuthentication() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(new MapPropertySource("test", Map.of("app.security.allowed-origins", "")));
            context.register(SecurityConfig.class, Fixtures.class);
            context.refresh();
            var mvc = MockMvcBuilders.webAppContextSetup(context)
                    .apply(springSecurity())
                    .build();
            mvc.perform(post("/api/lark/events")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(challenge(TOKEN)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.challenge").value("challenge-test-đúng"));
            mvc.perform(post("/api/lark/events")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(challenge("incorrect")))
                    .andExpect(status().isUnauthorized());
            mvc.perform(get("/api/lark/events")).andExpect(status().isUnauthorized());
            mvc.perform(post("/api/lark/events/other")).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/loads")).andExpect(status().isUnauthorized());
            verifyNoInteractions(context.getBean(InternalTokenService.class));
        }
    }
}
