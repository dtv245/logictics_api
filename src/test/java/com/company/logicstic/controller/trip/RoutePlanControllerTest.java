package com.company.logicstic.controller.trip;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.dto.routing.RouteObjective;
import com.company.logicstic.dto.routing.RoutePreviewRequest;
import com.company.logicstic.dto.routing.RoutePreviewView;
import com.company.logicstic.exception.GlobalExceptionHandler;
import com.company.logicstic.service.routing.RoutePreviewService;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class RoutePlanControllerTest {

    private final RoutePreviewService service = mock(RoutePreviewService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new RoutePlanController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void exposesPreviewUnderTheTripPathWithTheStandardEnvelope() throws Exception {
        UUID tripId = UUID.randomUUID();
        RoutePreviewView view = view(tripId);
        when(service.preview(eq(tripId), any())).thenReturn(view);

        mvc.perform(post("/api/trips/{tripId}/route-preview", tripId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"objective\":\"MIN_DISTANCE\",\"serviceMinutesPerStop\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.previewFingerprint").value("synthetic-fingerprint"))
                .andExpect(jsonPath("$.data.tripId").value(tripId.toString()))
                .andExpect(jsonPath("$.data.feasible").value(true));

        ArgumentCaptor<RoutePreviewRequest> captor = ArgumentCaptor.forClass(RoutePreviewRequest.class);
        verify(service).preview(eq(tripId), captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals(
                RouteObjective.MIN_DISTANCE, captor.getValue().objective());
        org.junit.jupiter.api.Assertions.assertEquals(5, captor.getValue().serviceMinutesPerStop());
    }

    @Test
    void acceptsAnOmittedBodyAndUsesServiceDefaults() throws Exception {
        UUID tripId = UUID.randomUUID();
        when(service.preview(eq(tripId), isNull())).thenReturn(view(tripId));

        mvc.perform(post("/api/trips/{tripId}/route-preview", tripId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).preview(eq(tripId), eq(null));
    }

    @Test
    void rejectsOutOfRangeServiceMinutesBeforeCallingTheService() throws Exception {
        mvc.perform(post("/api/trips/{tripId}/route-preview", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceMinutesPerStop\":999}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(service, never()).preview(any(), any());
        verifyNoInteractions(service);
    }

    private static RoutePreviewView view(UUID tripId) {
        return new RoutePreviewView(
                "synthetic-fingerprint",
                tripId,
                1L,
                "PLANNED",
                "FEASIBLE",
                true,
                true,
                true,
                "EXACT_OPTIMAL",
                "MIN_DISTANCE",
                "OSRM",
                "driving",
                "TRUCK_LOCATION",
                2,
                OffsetDateTime.ofInstant(Instant.ofEpochSecond(1_700_000_000L), ZoneOffset.UTC),
                100.0,
                true,
                true,
                List.of(),
                List.of(),
                List.of(),
                null,
                List.of());
    }
}
