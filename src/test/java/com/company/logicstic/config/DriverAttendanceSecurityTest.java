package com.company.logicstic.config;

import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

class DriverAttendanceSecurityTest {

    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().getPropertySources().addFirst(
                new org.springframework.core.env.MapPropertySource(
                        "cors-fixture", java.util.Map.of("app.security.allowed-origins",
                                "https://client.example.test")));
        context.register(SecurityConfig.class, Fixtures.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterEach
    void close() {
        context.close();
    }

    @Test
    void payrollRolesAreReadOnlyOnTimelineSummaryAndOverview() throws Exception {
        for (String role : new String[]{"PAYROLL", "PAYROLL_MANAGER"}) {
            for (String path : new String[]{
                    "/api/drivers/attendance/overview",
                    "/api/drivers/driver-1/attendance/timeline",
                    "/api/drivers/driver-1/attendance/summary"}) {
                mvc.perform(get(path).with(user("payroll").roles(role)))
                        .andExpect(status().isOk());
            }
            mvc.perform(post("/api/drivers/driver-1/attendance/shifts")
                            .with(user("payroll").roles(role)))
                    .andExpect(status().isForbidden());
            mvc.perform(put("/api/drivers/driver-1/attendance/shifts/shift-1")
                            .with(user("payroll").roles(role)))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/drivers/driver-1/attendance/shifts/shift-1/void")
                            .with(user("payroll").roles(role)))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/drivers/attendance/adjustments")
                            .with(user("payroll").roles(role)))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/drivers/attendance/adjustments/adjustment-1/approve")
                            .with(user("payroll").roles(role)))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/drivers/attendance/adjustments/adjustment-1/reject")
                            .with(user("payroll").roles(role)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void adminAndDispatcherCanReadAndWriteAttendance() throws Exception {
        for (String role : new String[]{"ADMIN", "DISPATCHER"}) {
            mvc.perform(get("/api/drivers/attendance/overview").with(user("ops").roles(role)))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/drivers/driver-1/attendance/timeline").with(user("ops").roles(role)))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/drivers/driver-1/attendance/summary").with(user("ops").roles(role)))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/drivers/driver-1/attendance/shifts").with(user("ops").roles(role)))
                    .andExpect(status().isOk());
            mvc.perform(put("/api/drivers/driver-1/attendance/shifts/shift-1").with(user("ops").roles(role)))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/drivers/driver-1/attendance/shifts/shift-1/void").with(user("ops").roles(role)))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/drivers/attendance/adjustments").with(user("ops").roles(role)))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/drivers/attendance/adjustments/adjustment-1/approve")
                            .with(user("ops").roles(role)))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/drivers/attendance/adjustments/adjustment-1/reject")
                            .with(user("ops").roles(role)))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void driverSelfServiceIsRestrictedToDriverRole() throws Exception {
        mvc.perform(get("/api/driver/me/attendance/current").with(user("driver").roles("DRIVER")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/driver/me/attendance/check-in").with(user("driver").roles("DRIVER")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/driver/me/attendance/check-out").with(user("driver").roles("DRIVER")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/driver/me/attendance/breaks/start").with(user("driver").roles("DRIVER")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/driver/me/attendance/breaks/end").with(user("driver").roles("DRIVER")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/driver/me/attendance/timeline").with(user("driver").roles("DRIVER")))
                .andExpect(status().isOk());

        mvc.perform(get("/api/driver/me/attendance/current").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/drivers/driver-1/attendance/timeline")
                        .with(user("driver").roles("DRIVER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/drivers/attendance/overview").with(user("driver").roles("DRIVER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousAndAccountantAreDeniedAttendanceEndpoints() throws Exception {
        for (String path : new String[]{
                "/api/driver/me/attendance/current",
                "/api/drivers/attendance/overview",
                "/api/drivers/driver-1/attendance/timeline",
                "/api/drivers/attendance/adjustments"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).with(user("accountant").roles("ACCOUNTANT")))
                    .andExpect(status().isForbidden());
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
        AttendanceProbe probe() {
            return new AttendanceProbe();
        }
    }

    @RestController
    static class AttendanceProbe {
        @GetMapping("/api/driver/me/attendance/current") String current() { return "ok"; }
        @PostMapping("/api/driver/me/attendance/check-in") String checkIn() { return "ok"; }
        @PostMapping("/api/driver/me/attendance/check-out") String checkOut() { return "ok"; }
        @PostMapping("/api/driver/me/attendance/breaks/start") String startBreak() { return "ok"; }
        @PostMapping("/api/driver/me/attendance/breaks/end") String endBreak() { return "ok"; }
        @GetMapping("/api/driver/me/attendance/timeline") String myTimeline() { return "ok"; }

        @GetMapping("/api/drivers/attendance/overview") String overview() { return "ok"; }
        @GetMapping("/api/drivers/attendance/adjustments") String adjustments() { return "ok"; }
        @PostMapping("/api/drivers/attendance/adjustments/{id}/approve") String approve() { return "ok"; }
        @PostMapping("/api/drivers/attendance/adjustments/{id}/reject") String reject() { return "ok"; }

        @GetMapping("/api/drivers/{driverId}/attendance/timeline") String timeline(
                @PathVariable String driverId) { return "ok"; }
        @GetMapping("/api/drivers/{driverId}/attendance/summary") String summary(
                @PathVariable String driverId) { return "ok"; }
        @PostMapping("/api/drivers/{driverId}/attendance/shifts") String createShift(
                @PathVariable String driverId) { return "ok"; }
        @PutMapping("/api/drivers/{driverId}/attendance/shifts/{shiftId}") String updateShift(
                @PathVariable String driverId, @PathVariable String shiftId) { return "ok"; }
        @PostMapping("/api/drivers/{driverId}/attendance/shifts/{shiftId}/void") String voidShift(
                @PathVariable String driverId, @PathVariable String shiftId) { return "ok"; }
    }
}
