package com.company.logicstic.service;

import com.company.logicstic.dto.load.RecordLoadEventRequest;
import com.company.logicstic.exception.BadRequestException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

class LoadTimelineServiceValidationTest {
    @Test void recordEventRejectsNullRequestAndOverlengthValuesBeforeRepositoryAccess() {
        LoadTimelineService directCall = mock(LoadTimelineService.class, CALLS_REAL_METHODS);
        UUID loadId = UUID.randomUUID();

        assertEquals("LOAD_EVENT_INPUT_REQUIRED", assertThrows(BadRequestException.class,
                () -> directCall.recordEvent(loadId, null)).getCode());

        RecordLoadEventRequest overlengthNote = new RecordLoadEventRequest("STATUS_CHANGED", null, null,
                null, null, null, null, null, null, null, null, "x".repeat(2001));
        BadRequestException exception = assertThrows(BadRequestException.class,
                () -> directCall.recordEvent(loadId, overlengthNote));
        assertEquals("LOAD_EVENT_FIELD_TOO_LONG", exception.getCode());
        assertEquals("note must be at most 2000 characters", exception.getMessage());
    }
}
