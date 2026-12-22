package com.company.logicstic.config;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;

/** The security chain must use the same ID/envelope as MVC failures. */
class SecurityErrorEnvelopeTest {
    @Test
    void anonymousAndForbiddenResponsesShareValidatedCorrelation() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(SecurityConfig.class, SecurityAccessControlTest.Fixtures.class);
            context.refresh();
            var mvc = MockMvcBuilders.webAppContextSetup(context)
                    .addFilters(new RequestIdFilter())
                    .apply(springSecurity())
                    .build();
            mvc.perform(get("/api/roles").header("X-Request-Id", "security-contract"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.type").value("about:blank"))
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.detail").value("Authentication is required"))
                    .andExpect(content().contentTypeCompatibleWith(org.springframework.http.MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.meta.requestId").value("security-contract"))
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(header().string("X-Request-Id", "security-contract"));
            mvc.perform(get("/api/roles")
                            .with(user("driver").roles("DRIVER"))
                            .header("X-Request-Id", "security-contract"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.type").value("about:blank"))
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.detail").value("Access is forbidden"))
                    .andExpect(content().contentTypeCompatibleWith(org.springframework.http.MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.meta.requestId").value("security-contract"))
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(header().string("X-Request-Id", "security-contract"));
        }
    }
}
