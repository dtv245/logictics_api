package com.company.logicstic.controller.driver;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.exception.GlobalExceptionHandler;
import com.company.logicstic.service.driver.DriverAttendanceReadService;
import com.company.logicstic.service.driver.DriverAttendanceService;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DriverAttendanceControllerValidationTest {

    private final UUID driverId = UUID.randomUUID();
    private final UUID shiftId = UUID.randomUUID();
    private DriverAttendanceService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(DriverAttendanceService.class);
        mvc = MockMvcBuilders.standaloneSetup(
                        new DriverAttendanceController(service, mock(DriverAttendanceReadService.class)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void manualShiftRequiresReasonAndValidTimes() throws Exception {
        mvc.perform(post("/api/drivers/{driverId}/attendance/shifts", driverId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkInAt":"2026-12-16T01:00:00Z","checkOutAt":"2026-12-16T09:00:00Z","reason":" "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("reason"));
        verifyNoInteractions(service);

        mvc.perform(post("/api/drivers/{driverId}/attendance/shifts", driverId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkOutAt":"2026-12-16T09:00:00Z","reason":"Chấm công hộ"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("checkInAt"));
        verifyNoInteractions(service);
    }

    @Test
    void validManualShiftRequestReachesServiceWith201() throws Exception {
        mvc.perform(post("/api/drivers/{driverId}/attendance/shifts", driverId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkInAt":"2026-12-16T01:00:00Z","checkOutAt":"2026-12-16T09:00:00Z",
                                 "breakMinutes":30,"reason":"Chấm công hộ"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));
        verify(service).createManualShift(eq(driverId), any());
    }

    @Test
    void updateShiftRequiresExpectedVersion() throws Exception {
        mvc.perform(put("/api/drivers/{driverId}/attendance/shifts/{shiftId}", driverId, shiftId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkInAt":"2026-12-16T01:00:00Z","checkOutAt":"2026-12-16T09:00:00Z",
                                 "reason":"Sửa giờ"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("expectedVersion"));
        verifyNoInteractions(service);
    }

    @Test
    void invalidUuidPathReturnsMalformedRequest() throws Exception {
        mvc.perform(put("/api/drivers/not-a-uuid/attendance/shifts/" + shiftId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkInAt":"2026-12-16T01:00:00Z","checkOutAt":"2026-12-16T09:00:00Z",
                                 "reason":"Sửa giờ","expectedVersion":1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }
}
