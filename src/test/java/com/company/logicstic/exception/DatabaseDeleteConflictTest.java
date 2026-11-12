package com.company.logicstic.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

class DatabaseDeleteConflictTest {

    @Test
    void foreignKeyFailureOnDeleteHasAUserReadableConflict() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getMethod()).thenReturn("DELETE");
        when(request.getRequestURI()).thenReturn("/api/trips/" + java.util.UUID.randomUUID());

        var failure = DatabaseFailures.classify(new SQLException("dependent row", "23503"), request);

        assertEquals(409, failure.status());
        assertEquals("RESOURCE_IN_USE", failure.code());
        assertEquals("Cannot delete this resource while dependent business records exist", failure.message());
    }
}
