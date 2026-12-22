package com.company.logicstic.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

/** Diagnostic stack locations survive while raw SQL/provider messages do not. */
class ErrorLogTest {
    @Test
    void nestedSensitiveMessagesAreRemovedFromDiagnosticThrowable() {
        var error = new IllegalStateException("password=private", new SQLException("Rejected financial row: private"));
        var safe = ErrorLog.sanitized(error);
        var out = new StringWriter();
        safe.printStackTrace(new PrintWriter(out));
        assertThat(out.toString())
                .contains("java.lang.IllegalStateException", "java.sql.SQLException", "ErrorLogTest")
                .doesNotContain("password=private", "Rejected financial row");
    }
}
