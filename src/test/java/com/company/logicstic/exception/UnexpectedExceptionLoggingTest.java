package com.company.logicstic.exception;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** BUG-15: the catch-all handler logs each failure once, at the level of its status, without raw messages. */
class UnexpectedExceptionLoggingTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final ListAppender<ILoggingEvent> events = new ListAppender<>();
    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/missing");

    @BeforeEach
    void attach() {
        events.start();
        logger.addAppender(events);
    }

    @AfterEach
    void detach() {
        logger.detachAppender(events);
    }

    @Test
    void clientErrorIsLoggedOnceAtInfoWithoutStackTrace() {
        var response = new GlobalExceptionHandler()
                .handleUnexpectedException(
                        new NoResourceFoundException(HttpMethod.GET, "/api/missing", "api/missing"), request);

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(events.list).hasSize(1);
        assertThat(events.list.getFirst().getLevel()).isEqualTo(Level.INFO);
        assertThat(events.list.getFirst().getThrowableProxy()).isNull();
    }

    @Test
    void serverErrorIsLoggedOnceWithoutItsMessage() {
        var response = new GlobalExceptionHandler()
                .handleUnexpectedException(
                        new IllegalStateException("select * from loads where secret='private'"), request);

        assertThat(response.getStatusCode().value()).isEqualTo(500);
        List<ILoggingEvent> errors =
                events.list.stream().filter(e -> e.getLevel() == Level.ERROR).toList();
        assertThat(errors).hasSize(1);
        assertThat(errors.getFirst().getFormattedMessage()).doesNotContain("private");
        assertThat(errors.getFirst().getThrowableProxy().getMessage()).doesNotContain("private");
    }
}
