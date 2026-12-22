package com.company.logicstic.ai.dispatch.evidence;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.company.logicstic.entity.DriverHosStatus;
import com.company.logicstic.entity.DriverPayPolicy;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.repository.DriverHosStatusRepository;
import com.company.logicstic.repository.DriverPayPolicyRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TruckRepository;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class DispatchEvidenceServiceTest {
    private final TruckRepository trucks = mock(TruckRepository.class);
    private final DriverHosStatusRepository hos = mock(DriverHosStatusRepository.class);
    private final DriverPayPolicyRepository pay = mock(DriverPayPolicyRepository.class);
    private final LoadRepository loads = mock(LoadRepository.class);

    @Test
    void reportsRoutingAndHosFreshnessConfigurationAsMissing() {
        DispatchEvidenceService service = service("", null, RestClient.builder());
        when(trucks.findAvailableWithMainDriver()).thenReturn(List.of());

        DispatchEvidenceService.Assessment assessment = service.assess(load(), 5);

        assertTrue(assessment.candidates().isEmpty());
        assertTrue(assessment
                .missingEvidence()
                .contains("Chưa cấu hình AI_DISPATCH_ROUTING_BASE_URL cho dịch vụ định tuyến."));
        assertTrue(assessment
                .missingEvidence()
                .contains("Chưa cấu hình AI_DISPATCH_HOS_MAX_AGE để xác định HOS còn mới."));
        assertTrue(assessment.missingEvidence().stream().anyMatch(s -> s.contains("Không có xe trạng thái AVAILABLE")));
        verifyNoInteractions(hos, pay);
    }

    @Test
    void reportsDriverHosRecordMissingAfterRoutingIsAvailable() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        Employee driver = new Employee();
        driver.setId(UUID.randomUUID());
        driver.setFirstName("Lan");
        driver.setLastName("Nguyen");
        driver.setStatus("ACTIVE");
        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        truck.setNumber("T-1");
        truck.setStatus("AVAILABLE");
        truck.setCurrentLocationLatitude(37.0);
        truck.setCurrentLocationLongitude(-122.0);
        truck.setMainDriver(driver);
        when(trucks.findAvailableWithMainDriver()).thenReturn(List.of(truck));

        var assessment =
                service("https://routing.test", Duration.ofHours(1), builder).assess(load(), 5);

        assertTrue(assessment.candidates().isEmpty());
        assertTrue(assessment.missingEvidence().stream()
                .anyMatch(s -> s.contains("Tài xế Lan Nguyen chưa có bản ghi HOS.")));
        server.verify();
        verify(hos).findByEmployee_IdIn(List.of(driver.getId()));
        verify(pay).findDriverPoliciesAtForDrivers(eq(List.of(driver.getId())), any());
    }

    @Test
    void createsDeterministicCandidateFromRoutingHosAndEffectivePayPolicy() {
        var assessment = eligibleAssessment(OffsetDateTime.now().minusMinutes(1));

        assertEquals(
                1, assessment.candidates().size(), assessment.missingEvidence().toString());
        var candidate = assessment.candidates().getFirst();
        assertEquals(3.0, candidate.totalRouteMiles(), 0.001);
        assertEquals(1800, candidate.driveTime().toSeconds());
        assertEquals(new java.math.BigDecimal("1.50"), candidate.driverPayEstimate());
        assertTrue(candidate.evidenceJson().contains("driver_hos_statuses"));
        assertTrue(assessment.missingEvidence().stream().anyMatch(s -> s.contains("nhiên liệu/tiêu hao xe")));
        lastServer.verify();
    }

    @Test
    void bug05_futurePickupKeepsADriverWithFreshHos() {
        // A HOS snapshot is always older than a future pickup; that alone must not exclude the driver.
        var assessment = eligibleAssessment(OffsetDateTime.now().plusHours(3));

        assertEquals(
                1, assessment.candidates().size(), assessment.missingEvidence().toString());
        assertTrue(assessment.missingEvidence().stream().noneMatch(s -> s.contains("thời điểm lấy hàng dự kiến")));
        lastServer.verify();
    }

    @Test
    void perf01_loadedLegIsRoutedOnceAndEvaluateUsesNoRepository() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        // truck 1 deadhead, the shared loaded leg, truck 2 deadhead: three requests for two trucks, not four
        server.expect(requestTo(containsString("/-122.0,37.0;-122.0,37.0")))
                .andRespond(withSuccess(
                        "{\"routes\":[{\"distance\":1609.344,\"duration\":600}]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/-122.0,37.0;-121.0,38.0")))
                .andRespond(withSuccess(
                        "{\"routes\":[{\"distance\":3218.688,\"duration\":1200}]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/-122.5,37.5;-122.0,37.0")))
                .andRespond(withSuccess(
                        "{\"routes\":[{\"distance\":3218.688,\"duration\":900}]}", MediaType.APPLICATION_JSON));
        List<Truck> fleet = new java.util.ArrayList<>();
        List<DriverHosStatus> statuses = new java.util.ArrayList<>();
        List<DriverPayPolicy> policies = new java.util.ArrayList<>();
        for (double[] at : new double[][] {{37.0, -122.0}, {37.5, -122.5}}) {
            Employee driver = new Employee();
            driver.setId(UUID.randomUUID());
            driver.setFirstName("D");
            driver.setLastName(String.valueOf(at[0]));
            driver.setStatus("ACTIVE");
            Truck truck = new Truck();
            truck.setId(UUID.randomUUID());
            truck.setNumber("T-" + at[0]);
            truck.setStatus("AVAILABLE");
            truck.setCurrentLocationLatitude(at[0]);
            truck.setCurrentLocationLongitude(at[1]);
            truck.setMainDriver(driver);
            DriverHosStatus status = new DriverHosStatus();
            status.setEmployee(driver);
            status.setLastUpdatedAt(OffsetDateTime.now());
            status.setDrivingMinutesRemaining(900);
            status.setOnDutyMinutesRemaining(1000);
            status.setCycleMinutesRemaining(2000);
            status.setIsInViolation(false);
            status.setTimeUntilBreakRequired(Duration.ofHours(10));
            DriverPayPolicy policy = new DriverPayPolicy();
            policy.setId(UUID.randomUUID());
            policy.setPolicyCode("DRIVER-MILE");
            policy.setPayMethod("PER_MILE");
            policy.setPerMileRate(new java.math.BigDecimal("0.50"));
            policy.setMileageBasis("PLANNED_ALL_MILES");
            policy.setCurrency("USD");
            policy.setDriver(driver);
            policy.setEffectiveFrom(java.time.LocalDate.now().minusDays(1));
            fleet.add(truck);
            statuses.add(status);
            policies.add(policy);
        }
        when(trucks.findAvailableWithMainDriver()).thenReturn(fleet);
        when(hos.findByEmployee_IdIn(any())).thenReturn(statuses);
        when(pay.findDriverPoliciesAtForDrivers(any(), any())).thenReturn(policies);
        DispatchEvidenceService service = service("https://routing.test", Duration.ofHours(1), builder);
        Load load = load();

        var preparation = service.prepare(load);
        // PERF-02: a fixed number of bulk reads, whatever the fleet size
        verify(trucks).findAvailableWithMainDriver();
        verify(loads).findTruckIdsWithActiveLoad(any(), eq(load.getId()));
        verify(hos).findByEmployee_IdIn(any());
        verify(pay).findDriverPoliciesAtForDrivers(any(), any());
        verifyNoMoreInteractions(trucks, loads, hos, pay);
        assertEquals(2, preparation.trucks().size());

        var assessment = service.evaluate(load, preparation, 5);

        assertEquals(
                2, assessment.candidates().size(), assessment.missingEvidence().toString());
        server.verify();
        verifyNoMoreInteractions(trucks, loads, hos, pay); // PERF-01: the routing phase reads nothing
    }

    @Test
    void perf01_aFailedLoadedLegIsReportedForEveryTruckWithoutRetrying() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(containsString("/-122.0,37.0;-122.0,37.0")))
                .andRespond(withSuccess(
                        "{\"routes\":[{\"distance\":1609.344,\"duration\":600}]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/-122.0,37.0;-121.0,38.0")))
                .andRespond(withSuccess("{\"routes\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/-122.0,37.0;-122.0,37.0")))
                .andRespond(withSuccess(
                        "{\"routes\":[{\"distance\":1609.344,\"duration\":600}]}", MediaType.APPLICATION_JSON));
        Employee a = driver("A"), b = driver("B");
        Truck t1 = truck("T-A", a), t2 = truck("T-B", b);
        when(trucks.findAvailableWithMainDriver()).thenReturn(List.of(t1, t2));
        when(hos.findByEmployee_IdIn(any())).thenReturn(List.of(freshHos(a), freshHos(b)));
        when(pay.findDriverPoliciesAtForDrivers(any(), any())).thenReturn(List.of(policy(a), policy(b)));

        var assessment =
                service("https://routing.test", Duration.ofHours(1), builder).assess(load(), 5);

        assertTrue(assessment.candidates().isEmpty());
        assertTrue(assessment.missingEvidence().stream().anyMatch(m -> m.contains("xe T-A")));
        assertTrue(assessment.missingEvidence().stream().anyMatch(m -> m.contains("xe T-B")));
        server.verify();
    }

    private static Employee driver(String name) {
        Employee driver = new Employee();
        driver.setId(UUID.randomUUID());
        driver.setFirstName(name);
        driver.setLastName("X");
        driver.setStatus("ACTIVE");
        return driver;
    }

    private static Truck truck(String number, Employee driver) {
        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        truck.setNumber(number);
        truck.setStatus("AVAILABLE");
        truck.setCurrentLocationLatitude(37.0);
        truck.setCurrentLocationLongitude(-122.0);
        truck.setMainDriver(driver);
        return truck;
    }

    private static DriverHosStatus freshHos(Employee driver) {
        DriverHosStatus status = new DriverHosStatus();
        status.setEmployee(driver);
        status.setLastUpdatedAt(OffsetDateTime.now());
        status.setDrivingMinutesRemaining(900);
        status.setOnDutyMinutesRemaining(1000);
        status.setCycleMinutesRemaining(2000);
        status.setIsInViolation(false);
        status.setTimeUntilBreakRequired(Duration.ofHours(10));
        return status;
    }

    private static DriverPayPolicy policy(Employee driver) {
        DriverPayPolicy policy = new DriverPayPolicy();
        policy.setId(UUID.randomUUID());
        policy.setPolicyCode("DRIVER-MILE");
        policy.setPayMethod("PER_MILE");
        policy.setPerMileRate(new java.math.BigDecimal("0.50"));
        policy.setMileageBasis("PLANNED_ALL_MILES");
        policy.setCurrency("USD");
        policy.setDriver(driver);
        policy.setEffectiveFrom(java.time.LocalDate.now().minusDays(1));
        return policy;
    }

    private MockRestServiceServer lastServer;

    private DispatchEvidenceService.Assessment eligibleAssessment(OffsetDateTime pickup) {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        lastServer = server;
        server.expect(requestTo(containsString("routing.test/route/v1/driving/")))
                .andRespond(withSuccess(
                        "{\"routes\":[{\"distance\":1609.344,\"duration\":600}]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("routing.test/route/v1/driving/")))
                .andRespond(withSuccess(
                        "{\"routes\":[{\"distance\":3218.688,\"duration\":1200}]}", MediaType.APPLICATION_JSON));
        Employee driver = new Employee();
        driver.setId(UUID.randomUUID());
        driver.setFirstName("Lan");
        driver.setLastName("Nguyen");
        driver.setStatus("ACTIVE");
        Truck truck = new Truck();
        truck.setId(UUID.randomUUID());
        truck.setNumber("T-1");
        truck.setStatus("AVAILABLE");
        truck.setCurrentLocationLatitude(37.0);
        truck.setCurrentLocationLongitude(-122.0);
        truck.setMainDriver(driver);
        DriverHosStatus status = new DriverHosStatus();
        status.setEmployee(driver);
        status.setLastUpdatedAt(OffsetDateTime.now());
        status.setDrivingMinutesRemaining(900);
        status.setOnDutyMinutesRemaining(1000);
        status.setCycleMinutesRemaining(2000);
        status.setIsInViolation(false);
        status.setTimeUntilBreakRequired(Duration.ofHours(10));
        DriverPayPolicy policy = new DriverPayPolicy();
        policy.setId(UUID.randomUUID());
        policy.setPolicyCode("DRIVER-MILE");
        policy.setPayMethod("PER_MILE");
        policy.setPerMileRate(new java.math.BigDecimal("0.50"));
        policy.setMileageBasis("PLANNED_ALL_MILES");
        policy.setCurrency("USD");
        policy.setDriver(driver);
        Load load = load();
        load.setRequestedPickupDate(pickup);
        policy.setEffectiveFrom(load.getRequestedPickupDate().toLocalDate());
        when(trucks.findAvailableWithMainDriver()).thenReturn(List.of(truck));
        when(hos.findByEmployee_IdIn(any())).thenReturn(List.of(status));
        when(pay.findDriverPoliciesAtForDrivers(any(), any())).thenReturn(List.of(policy));

        return service("https://routing.test", Duration.ofHours(1), builder).assess(load, 5);
    }

    private DispatchEvidenceService service(String routingUrl, Duration hosAge, RestClient.Builder builder) {
        return new DispatchEvidenceService(
                trucks,
                hos,
                pay,
                loads,
                JsonMapper.builder().build(),
                builder,
                routingUrl,
                hosAge == null ? "" : hosAge.toString());
    }

    private static Load load() {
        Load load = new Load();
        load.setId(UUID.randomUUID());
        load.setNumber(123L);
        load.setOriginLocationLatitude(37.0);
        load.setOriginLocationLongitude(-122.0);
        load.setDestinationLocationLatitude(38.0);
        load.setDestinationLocationLongitude(-121.0);
        load.setRequestedPickupDate(OffsetDateTime.now().minusMinutes(2));
        load.setRequestedDeliveryDate(OffsetDateTime.now().plusDays(1));
        return load;
    }
}
