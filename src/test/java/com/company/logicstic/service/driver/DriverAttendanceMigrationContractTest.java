package com.company.logicstic.service.driver;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DriverAttendanceMigrationContractTest {

    private static final String PATH = "/db/migration/tenant/V64__create_driver_attendance_tables.sql";
    private static String sql;

    @BeforeAll
    static void readMigration() throws IOException {
        try (var input = DriverAttendanceMigrationContractTest.class.getResourceAsStream(PATH)) {
            assertThat(input).as("V64 attendance migration resource").isNotNull();
            sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void createsTheThreeAttendanceTablesWithDriverFk() {
        assertThat(sql)
                .contains(
                        "CREATE TABLE IF NOT EXISTS public.driver_attendance_shifts",
                        "CREATE TABLE IF NOT EXISTS public.driver_attendance_breaks",
                        "CREATE TABLE IF NOT EXISTS public.driver_attendance_adjustments",
                        "FOREIGN KEY (employee_id) REFERENCES public.employees (id) ON DELETE RESTRICT",
                        "FOREIGN KEY (shift_id) REFERENCES public.driver_attendance_shifts (id) ON DELETE CASCADE");
    }

    @Test
    void enforcesSingleActiveShiftAndSingleOpenBreakWithPartialUniqueIndexes() {
        assertThat(sql)
                .contains(
                        "CREATE UNIQUE INDEX IF NOT EXISTS uq_driver_attendance_shifts_active_per_driver",
                        "WHERE status IN ('OPEN', 'ON_BREAK')",
                        "CREATE UNIQUE INDEX IF NOT EXISTS uq_driver_attendance_breaks_open_per_shift",
                        "WHERE ended_at IS NULL");
    }

    @Test
    void addsTimelineIndexesCheckConstraintsAndOptimisticVersion() {
        assertThat(sql)
                .contains(
                        "ix_driver_attendance_shifts_employee_work_date",
                        "ix_driver_attendance_shifts_work_date_status",
                        "ix_driver_attendance_breaks_shift_started",
                        "ix_driver_attendance_adjustments_status_requested",
                        "ix_driver_attendance_adjustments_shift",
                        "CHECK (check_out_at IS NULL OR check_out_at >= check_in_at)",
                        "CHECK (ended_at IS NULL OR ended_at >= started_at)",
                        "standard_shift_minutes integer NOT NULL DEFAULT 480",
                        "version bigint NOT NULL DEFAULT 0");
    }
}
