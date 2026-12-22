package com.company.logicstic.config;

import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.integration.lark.auth.LarkAuthService;
import com.company.logicstic.integration.lark.auth.LarkAuthenticationFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

class SecurityAccessControlTest {

    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment()
                .getPropertySources()
                .addFirst(new org.springframework.core.env.MapPropertySource(
                        "cors-fixture",
                        java.util.Map.of("app.security.allowed-origins", "https://client.example.test")));
        context.register(SecurityConfig.class, Fixtures.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @AfterEach
    void close() {
        context.close();
    }

    @Test
    void blocksAnonymousAccessToProtectedCoreEndpoints() throws Exception {
        String[] protectedPaths = {
            "/api/customers",
            "/api/loads",
            "/api/payments",
            "/api/trips",
            "/api/trucks",
            "/api/drivers",
            "/api/employees",
            "/api/roles",
            "/api/documents",
            "/api/terminals",
            "/api/containers",
            "/api/reports/financials/monthly",
            "/api/reports/operations/on-time-delivery",
            "/api/notifications",
            "/api/inspections"
        };
        for (String path : protectedPaths) {
            mvc.perform(get(path).header("X-Request-Id", "security-test"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code")
                            .value("UNAUTHORIZED"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                    "$.meta.requestId")
                            .value("security-test"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                            .string("Cache-Control", "no-store"));
        }
    }

    @Test
    void allowsAnonymousAccessToPublicEndpoints() throws Exception {
        String[] publicPaths = {
            "/actuator/health",
            "/health",
            "/api/health",
            "/v3/api-docs",
            "/swagger-ui/index.html",
            "/swagger-ui.html",
            "/api/auth/lark/login"
        };
        for (String path : publicPaths) {
            mvc.perform(get(path)).andExpect(status().isOk());
        }
        mvc.perform(post("/api/payroll/provider-callbacks/ping")).andExpect(status().isOk());
    }

    @Test
    void publicPathsAreRestrictedToTheirApprovedMethods() throws Exception {
        mvc.perform(post("/api/health")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/payroll/provider-callbacks/ping")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/lark/new-operation")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/lark/callback")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/future-business-route")).andExpect(status().isUnauthorized());
    }

    @Test
    void corsPreflightDoesNotAuthorizeTheActualBusinessRequest() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/payments")
                        .header("Origin", "https://client.example.test")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization,Content-Type,cache-control"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Access-Control-Allow-Origin", "https://client.example.test"));
        mvc.perform(post("/api/payments").header("Origin", "https://client.example.test"))
                .andExpect(status().isUnauthorized());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/payments")
                        .header("Origin", "https://untrusted.example.test")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    void bug14_corsAllowsIdempotencyKeyAndExposesPaginationHeaders() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/loads")
                        .header("Origin", "https://client.example.test")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization,Content-Type,Idempotency-Key"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string(
                                "Access-Control-Allow-Headers",
                                org.hamcrest.Matchers.containsStringIgnoringCase("Idempotency-Key")));
        var exposed = context.getBean(
                        "corsConfigurationSource", org.springframework.web.cors.CorsConfigurationSource.class)
                .getCorsConfiguration(new org.springframework.mock.web.MockHttpServletRequest("GET", "/api/loads"))
                .getExposedHeaders();
        org.junit.jupiter.api.Assertions.assertTrue(
                exposed.containsAll(java.util.List.of(
                        "X-Request-Id",
                        "Retry-After",
                        "X-Pagination-Page",
                        "X-Pagination-Size",
                        "X-Pagination-Total",
                        "X-Pagination-Total-Pages",
                        "X-Pagination-Has-Next")),
                exposed::toString);
    }

    @Test
    void driverCannotReadPaymentsAndReceivesNormalized403() throws Exception {
        mvc.perform(get("/api/payments").with(user("driver").roles("DRIVER")))
                .andExpect(status().isForbidden())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code")
                        .value("FORBIDDEN"));
    }

    @Test
    void enforcesRoleBasedAccessControlForAdminEndpoints() throws Exception {
        // Driver cannot access role management
        mvc.perform(get("/api/roles").with(user("driver").roles("DRIVER"))).andExpect(status().isForbidden());

        // Dispatcher cannot access role management
        mvc.perform(get("/api/roles").with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isForbidden());

        // Admin can access role management
        mvc.perform(get("/api/roles").with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
    }

    @Test
    void permitsDispatcherToAccessOperationsEndpoints() throws Exception {
        mvc.perform(get("/api/loads").with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/trips").with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk());
    }

    @Test
    void permitsAccountantToAccessBillingEndpoints() throws Exception {
        mvc.perform(get("/api/payments").with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/invoices").with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk());
    }

    @Test
    void enforcesSecurityHeadersIncludingFrameOptionsDeny() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("X-Frame-Options", "DENY"));
    }

    @Test
    void expensesFallbackRequiresAdminOrAccountant() throws Exception {
        mvc.perform(get("/api/expenses/test-expense").with(user("driver").roles("DRIVER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/expenses/test-expense").with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/expenses/test-expense").with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk());
    }

    @Test
    void terminalsFollowTheOperationsMatrixExactly() throws Exception {
        mvc.perform(get("/api/terminals").with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/terminals").with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/terminals").with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
        mvc.perform(get("/api/terminals").with(user("driver").roles("DRIVER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/terminals").with(user("payroll").roles("PAYROLL")))
                .andExpect(status().isForbidden());
    }

    @Test
    void terminalCrudFollowsTheOperationsMatrixExactly() throws Exception {
        for (String role : new String[] {"ADMIN", "ACCOUNTANT", "DISPATCHER"}) {
            mvc.perform(post("/api/terminals").with(user(role.toLowerCase()).roles(role)))
                    .andExpect(status().isOk());
            mvc.perform(put("/api/terminals/terminal-1")
                            .with(user(role.toLowerCase()).roles(role)))
                    .andExpect(status().isOk());
            mvc.perform(delete("/api/terminals/terminal-1")
                            .with(user(role.toLowerCase()).roles(role)))
                    .andExpect(status().isOk());
        }
        for (String role : new String[] {"DRIVER", "PAYROLL", "PAYROLL_MANAGER"}) {
            mvc.perform(post("/api/terminals").with(user(role.toLowerCase()).roles(role)))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/terminals/terminal-1")
                            .with(user(role.toLowerCase()).roles(role)))
                    .andExpect(status().isForbidden());
            mvc.perform(delete("/api/terminals/terminal-1")
                            .with(user(role.toLowerCase()).roles(role)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/terminals")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/terminals/terminal-1")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/terminals/terminal-1")).andExpect(status().isUnauthorized());
    }

    @Test
    void routePreviewFollowsTheTripOperationsRoles() throws Exception {
        mvc.perform(post("/api/trips/trip-1/route-preview").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/trips/trip-1/route-preview")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/trips/trip-1/route-preview")
                        .with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/trips/trip-1/route-preview").with(user("driver").roles("DRIVER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/trips/trip-1/route-preview")).andExpect(status().isUnauthorized());
    }

    @Test
    void reportsFollowTheFinanceMatrixExactly() throws Exception {
        mvc.perform(get("/api/reports/financials/monthly")
                        .with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/reports/financials/monthly").with(user("payroll").roles("PAYROLL")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/reports/financials/monthly")
                        .with(user("payroll-manager").roles("PAYROLL_MANAGER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/reports/financials/monthly")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/reports/financials/monthly").with(user("driver").roles("DRIVER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void documentsFollowTheOperationsMatrixExactly() throws Exception {
        mvc.perform(get("/api/documents").with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/documents").with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/documents").with(user("driver").roles("DRIVER"))).andExpect(status().isForbidden());
    }

    @Test
    void sensitiveDriverProfileIsAdminOnlyWhileDriverCrudIsDispatcherScoped() throws Exception {
        mvc.perform(get("/api/drivers/driver-1/profile/sensitive")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/drivers/driver-1/profile/sensitive")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());

        mvc.perform(get("/api/drivers").with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/drivers").with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk());
    }

    @Test
    void dispatcherCanReadOperationalReportsButNotFinancialReports() throws Exception {
        mvc.perform(get("/api/reports/operations/on-time-delivery")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/reports/operations/on-time-delivery")
                        .with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/reports/operations/on-time-delivery")
                        .with(user("payroll").roles("PAYROLL")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/reports/operations/on-time-delivery")
                        .with(user("driver").roles("DRIVER")))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/reports/financials/monthly")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isForbidden());

        // Only GET is widened. A write on an operations path stays finance-only.
        mvc.perform(post("/api/reports/operations/on-time-delivery")
                        .with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/reports/operations/on-time-delivery")
                        .with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk());
    }

    @Test
    void containersFollowTheOperationsMatrixExactly() throws Exception {
        mvc.perform(get("/api/containers").with(user("dispatcher").roles("DISPATCHER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/containers").with(user("accountant").roles("ACCOUNTANT")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/containers").with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
        mvc.perform(get("/api/containers").with(user("driver").roles("DRIVER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/containers").with(user("payroll").roles("PAYROLL")))
                .andExpect(status().isForbidden());
    }

    @Test
    void removedDriverSelfServiceRoutesAreUnknownPathsForEveryRole() throws Exception {
        for (String path :
                new String[] {"/api/driver/me/profile", "/api/driver/me/payslips", "/api/driver/me/attendance/current"
                }) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            for (String role : new String[] {"ADMIN", "DISPATCHER", "DRIVER"}) {
                mvc.perform(get(path).with(user("someone").roles(role))).andExpect(status().isNotFound());
            }
        }
    }

    @Configuration
    @EnableWebMvc
    static class Fixtures {
        @Bean
        LarkAuthenticationFilter tokenFilter() {
            return new LarkAuthenticationFilter(mock(LarkAuthService.class));
        }

        @Bean
        ProbeController probe() {
            return new ProbeController();
        }
    }

    @RestController
    static class ProbeController {
        @GetMapping("/actuator/health")
        String actuatorHealth() {
            return "ok";
        }

        @GetMapping("/health")
        String health() {
            return "ok";
        }

        @GetMapping("/api/health")
        String apiHealth() {
            return "ok";
        }

        @GetMapping("/v3/api-docs")
        String apiDocs() {
            return "ok";
        }

        @GetMapping("/swagger-ui/index.html")
        String swaggerUi() {
            return "ok";
        }

        @GetMapping("/swagger-ui.html")
        String swaggerHtml() {
            return "ok";
        }

        @GetMapping("/api/auth/lark/login")
        String larkLogin() {
            return "ok";
        }

        @PostMapping("/api/payroll/provider-callbacks/ping")
        String payrollCallback() {
            return "ok";
        }

        @GetMapping("/api/roles")
        String roles() {
            return "ok";
        }

        @GetMapping("/api/employees")
        String employees() {
            return "ok";
        }

        @GetMapping("/api/drivers")
        String drivers() {
            return "ok";
        }

        @GetMapping("/api/customers")
        String customers() {
            return "ok";
        }

        @GetMapping("/api/trucks")
        String trucks() {
            return "ok";
        }

        @GetMapping("/api/loads")
        String loads() {
            return "ok";
        }

        @GetMapping("/api/trips")
        String trips() {
            return "ok";
        }

        @PostMapping("/api/trips/{tripId}/route-preview")
        String routePreview() {
            return "ok";
        }

        @GetMapping("/api/documents")
        String documents() {
            return "ok";
        }

        @GetMapping("/api/terminals")
        String terminals() {
            return "ok";
        }

        @PostMapping("/api/terminals")
        String createTerminal() {
            return "ok";
        }

        @PutMapping("/api/terminals/{id}")
        String updateTerminal() {
            return "ok";
        }

        @DeleteMapping("/api/terminals/{id}")
        String deleteTerminal() {
            return "ok";
        }

        @GetMapping("/api/containers")
        String containers() {
            return "ok";
        }

        @GetMapping("/api/reports/financials/monthly")
        String monthlyFinancials() {
            return "ok";
        }

        @GetMapping("/api/reports/operations/on-time-delivery")
        String operationalReports() {
            return "ok";
        }

        @PostMapping("/api/reports/operations/on-time-delivery")
        String operationalReportWrite() {
            return "ok";
        }

        @GetMapping("/api/drivers/driver-1/profile/sensitive")
        String sensitiveDriverProfile() {
            return "ok";
        }

        @GetMapping("/api/inspections")
        String inspections() {
            return "ok";
        }

        @GetMapping("/api/payments")
        String payments() {
            return "ok";
        }

        @GetMapping("/api/invoices")
        String invoices() {
            return "ok";
        }

        @GetMapping("/api/notifications")
        String notifications() {
            return "ok";
        }

        @GetMapping("/api/expenses/test-expense")
        String testExpense() {
            return "ok";
        }
    }
}
