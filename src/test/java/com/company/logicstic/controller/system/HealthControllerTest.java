package com.company.logicstic.controller.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * The frontend bootstrap state machine reads /api/health and requires four string
 * fields ({@code application}, {@code database}, {@code profiles}, {@code status})
 * with {@code database = enabled} before it opens business routes. Keep that
 * contract pinned here.
 */
class HealthControllerTest {

    @Test
    void readinessReportsEnabledDatabaseWithFullContractWhenReachable() throws Exception {
        HealthController controller = controllerWith(reachableDataSource());

        ResponseEntity<Map<String, String>> response = controller.readiness();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        Map<String, String> body = response.getBody();
        assertEquals("logicstic", body.get("application"));
        assertEquals("enabled", body.get("database"));
        assertEquals("default", body.get("profiles"));
        assertEquals("UP", body.get("status"));
    }

    @Test
    void readinessFailsClosedWhenDatabaseIsUnreachable() throws Exception {
        DataSource datasource = mock(DataSource.class);
        when(datasource.getConnection()).thenThrow(new SQLException("down"));

        ResponseEntity<Map<String, String>> response = controllerWith(datasource).readiness();

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals("DOWN", response.getBody().get("status"));
        assertEquals("DOWN", response.getBody().get("database"));
        assertEquals("logicstic", response.getBody().get("application"));
        assertEquals("default", response.getBody().get("profiles"));
    }

    @Test
    void readinessReportsDisabledDatabaseWhenNoDataSourceIsConfigured() {
        Environment environment = environment();
        HealthController controller = new HealthController(
                environment, emptyProvider(), emptyProvider());

        ResponseEntity<Map<String, String>> response = controller.readiness();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("UP", response.getBody().get("status"));
        assertEquals("disabled", response.getBody().get("database"));
    }

    @Test
    void livenessReportsFullContractWithoutTouchingTheDatabase() throws Exception {
        HealthController controller = controllerWith(reachableDataSource());

        ResponseEntity<Map<String, String>> response = controller.liveness();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("logicstic", response.getBody().get("application"));
        assertEquals("enabled", response.getBody().get("database"));
        assertEquals("default", response.getBody().get("profiles"));
        assertEquals("UP", response.getBody().get("status"));
    }

    private static HealthController controllerWith(DataSource datasource) {
        @SuppressWarnings("unchecked")
        ObjectProvider<DataSource> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(datasource);
        return new HealthController(environment(), provider, emptyProvider());
    }

    private static DataSource reachableDataSource() throws SQLException {
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        when(statement.execute("SELECT 1")).thenReturn(true);
        when(connection.createStatement()).thenReturn(statement);
        DataSource datasource = mock(DataSource.class);
        when(datasource.getConnection()).thenReturn(connection);
        return datasource;
    }

    private static Environment environment() {
        Environment environment = mock(Environment.class);
        when(environment.getProperty("spring.application.name", "logicstic")).thenReturn("logicstic");
        when(environment.getActiveProfiles()).thenReturn(new String[0]);
        when(environment.getDefaultProfiles()).thenReturn(new String[]{"default"});
        return environment;
    }

    private static ObjectProvider<DataSource> emptyProvider() {
        @SuppressWarnings("unchecked")
        ObjectProvider<DataSource> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
