package com.company.logicstic.ai.dispatch.evidence;

import com.company.logicstic.entity.DriverHosStatus;
import com.company.logicstic.entity.DriverPayPolicy;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.repository.DriverHosStatusRepository;
import com.company.logicstic.repository.DriverPayPolicyRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TruckRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Builds deterministic, source-backed dispatch evidence. It never uses Load.distance as road distance.
 *
 * <p>An assessment has two phases so callers can keep the database connection out of the HTTP calls:
 * {@link #prepare} reads everything it needs (inside the caller's transaction) and {@link #evaluate}
 * only calls the routing service on that snapshot. {@link #assess} runs both.</p>
 */
@Service
public class DispatchEvidenceService {
    public record Candidate(
            Truck truck,
            double deadheadMiles,
            double totalRouteMiles,
            Duration driveTime,
            OffsetDateTime eta,
            int drivingMinutesRemaining,
            BigDecimal driverPayEstimate,
            String payCurrency,
            BigDecimal score,
            String evidenceJson,
            String reasoning) {}

    public record Assessment(List<Candidate> candidates, List<String> missingEvidence) {
        public Assessment {
            candidates = List.copyOf(candidates);
            missingEvidence = List.copyOf(missingEvidence);
        }
    }

    public record FeasibilityResult(boolean ok, String reason) {
        public static FeasibilityResult success() {
            return new FeasibilityResult(true, null);
        }

        public static FeasibilityResult failure(String reason) {
            return new FeasibilityResult(false, reason);
        }
    }
    /** A truck whose driver, HOS and pay data passed every database check; only routing remains. */
    public record ReadyTruck(Truck truck, DriverHosStatus hos, DriverPayPolicy pay) {}
    /** Database snapshot of an assessment; fully loaded, so it stays usable after its transaction ended. */
    public record Preparation(List<ReadyTruck> trucks, List<String> missingEvidence, boolean routable) {
        public Preparation {
            trucks = List.copyOf(trucks);
            missingEvidence = List.copyOf(missingEvidence);
        }
    }

    private record Route(double miles, Duration duration) {}

    private final TruckRepository truckRepository;
    private final DriverHosStatusRepository hosRepository;
    private final DriverPayPolicyRepository payRepository;
    private final LoadRepository loadRepository;
    private final ObjectMapper objectMapper;
    private final String routingBaseUrl;
    private final Duration hosMaxAge;
    private final RestClient restClient;

    @Autowired
    public DispatchEvidenceService(
            TruckRepository truckRepository,
            DriverHosStatusRepository hosRepository,
            DriverPayPolicyRepository payRepository,
            LoadRepository loadRepository,
            ObjectMapper objectMapper,
            RestClient.Builder restClientBuilder,
            @Value("${ai.dispatch.routing.base-url:}") String routingBaseUrl,
            @Value("${ai.dispatch.hos.max-age:}") String hosMaxAge) {
        this.truckRepository = truckRepository;
        this.hosRepository = hosRepository;
        this.payRepository = payRepository;
        this.loadRepository = loadRepository;
        this.objectMapper = objectMapper;
        this.routingBaseUrl = routingBaseUrl == null ? "" : routingBaseUrl.trim();
        this.hosMaxAge = parseDuration(hosMaxAge);
        this.restClient = restClientBuilder.build();
    }

    public Assessment assess(Load load, Integer requestedLimit) {
        return evaluate(load, prepare(load), requestedLimit);
    }

    /** Database phase: candidate trucks with their driver, HOS and pay policy, read in a fixed number of queries. */
    public Preparation prepare(Load load) {
        Set<String> missing = new LinkedHashSet<>();
        if (!hasCoordinates(
                load.getOriginLocationLatitude(),
                load.getOriginLocationLongitude(),
                load.getDestinationLocationLatitude(),
                load.getDestinationLocationLongitude())) {
            missing.add("Load " + load.getNumber() + " thiếu tọa độ lấy hàng hoặc giao hàng.");
        }
        if (load.getRequestedPickupDate() == null) {
            missing.add("Load " + load.getNumber() + " chưa có thời điểm lấy hàng để tính ETA.");
        }
        if (load.getRequestedDeliveryDate() == null) {
            missing.add("Load " + load.getNumber() + " chưa có deadline giao hàng để đối chiếu ETA.");
        }
        if (routingBaseUrl.isBlank()) {
            missing.add("Chưa cấu hình AI_DISPATCH_ROUTING_BASE_URL cho dịch vụ định tuyến.");
        }
        if (hosMaxAge == null || hosMaxAge.isZero() || hosMaxAge.isNegative()) {
            missing.add("Chưa cấu hình AI_DISPATCH_HOS_MAX_AGE để xác định HOS còn mới.");
        }

        // One query with the main driver fetched, instead of findAll() plus a lazy load per truck.
        List<Truck> trucks = truckRepository.findAvailableWithMainDriver().stream()
                .filter(t -> !Boolean.TRUE.equals(load.getIsHazmat()) || Boolean.TRUE.equals(t.getIsHazmatPlacarded()))
                .toList();
        if (!trucks.isEmpty()) {
            Set<UUID> busy = new HashSet<>(loadRepository.findTruckIdsWithActiveLoad(
                    trucks.stream().map(Truck::getId).toList(), load.getId()));
            trucks = trucks.stream().filter(t -> !busy.contains(t.getId())).toList();
        }
        if (trucks.isEmpty()) {
            missing.add("Không có xe trạng thái AVAILABLE có tài xế chính phù hợp trong cơ sở dữ liệu.");
        }

        if (!hasCoordinates(
                        load.getOriginLocationLatitude(),
                        load.getOriginLocationLongitude(),
                        load.getDestinationLocationLatitude(),
                        load.getDestinationLocationLongitude())
                || load.getRequestedPickupDate() == null
                || load.getRequestedDeliveryDate() == null
                || routingBaseUrl.isBlank()
                || hosMaxAge == null
                || hosMaxAge.isZero()
                || hosMaxAge.isNegative()) {
            return new Preparation(List.of(), List.copyOf(missing), false);
        }

        OffsetDateTime now = OffsetDateTime.now();
        LocalDate payDate = load.getRequestedPickupBusinessDate() != null
                ? load.getRequestedPickupBusinessDate()
                : load.getRequestedPickupDate().toLocalDate();
        List<UUID> driverIds =
                trucks.stream().map(t -> t.getMainDriver().getId()).distinct().toList();
        Map<UUID, DriverHosStatus> hosByDriver = driverIds.isEmpty()
                ? Map.of()
                : hosRepository.findByEmployee_IdIn(driverIds).stream()
                        .collect(Collectors.toMap(h -> h.getEmployee().getId(), h -> h, (first, second) -> first));
        Map<UUID, List<DriverPayPolicy>> policiesByDriver = driverIds.isEmpty()
                ? Map.of()
                : payRepository.findDriverPoliciesAtForDrivers(driverIds, payDate).stream()
                        .collect(Collectors.groupingBy(
                                p -> p.getDriver().getId(), LinkedHashMap::new, Collectors.toList()));
        DefaultPolicy defaultPolicy = new DefaultPolicy(payDate);

        List<ReadyTruck> ready = new ArrayList<>();
        for (Truck truck : trucks) {
            var driver = truck.getMainDriver();
            List<String> candidateMissing = new ArrayList<>();
            if (!"ACTIVE".equalsIgnoreCase(driver.getStatus())) {
                candidateMissing.add("Tài xế " + driverName(driver) + " không ở trạng thái ACTIVE.");
            }
            if (!hasCoordinates(truck.getCurrentLocationLatitude(), truck.getCurrentLocationLongitude())) {
                candidateMissing.add("Xe " + truck.getNumber() + " chưa có tọa độ vị trí hiện tại.");
            }
            DriverHosStatus hos = hosByDriver.get(driver.getId());
            if (hos == null) {
                candidateMissing.add("Tài xế " + driverName(driver) + " chưa có bản ghi HOS.");
            } else if (hos.getLastUpdatedAt() == null || hos.getLastUpdatedAt().isBefore(now.minus(hosMaxAge))) {
                candidateMissing.add("Bản ghi HOS của tài xế " + driverName(driver) + " đã quá hạn (cập nhật lần cuối: "
                        + hos.getLastUpdatedAt() + ").");
            } else if (Boolean.TRUE.equals(hos.getIsInViolation())) {
                candidateMissing.add("Tài xế " + driverName(driver) + " đang có vi phạm HOS.");
            }
            if (hos != null && hos.getTimeUntilBreakRequired() == null) {
                candidateMissing.add(
                        "Bản ghi HOS của tài xế " + driverName(driver) + " chưa có thời gian đến kỳ nghỉ bắt buộc.");
            }
            // No "HOS updated before the pickup time" rule: a past snapshot is always
            // older than a future pickup, so that rule excluded every future load.
            // Freshness is bounded by hosMaxAge above, trucks busy on another active
            // load are filtered out earlier, and remaining hours only grow with rest,
            // so the current HOS is a conservative bound for a later pickup.
            DriverPayPolicy pay = effectiveAt(policiesByDriver.getOrDefault(driver.getId(), List.of()), payDate)
                    .orElseGet(defaultPolicy::get);
            if (pay == null || !hasSupportedPayBasis(pay)) {
                candidateMissing.add("Chưa có đơn giá lương hiệu lực có thể tính từ tuyến dự kiến cho tài xế "
                        + driverName(driver) + ".");
            }
            if (!candidateMissing.isEmpty()) {
                missing.addAll(candidateMissing);
                continue;
            }
            ready.add(new ReadyTruck(truck, hos, pay));
        }
        return new Preparation(ready, List.copyOf(missing), true);
    }

    /**
     * Routing phase: no repository access, so it can run outside any transaction. The loaded leg
     * (origin to destination) is the same for every truck and is requested once.
     */
    public Assessment evaluate(Load load, Preparation preparation, Integer requestedLimit) {
        Set<String> missing = new LinkedHashSet<>(preparation.missingEvidence());
        if (!preparation.routable()) {
            return new Assessment(List.of(), List.copyOf(missing));
        }
        List<Candidate> eligible = new ArrayList<>();
        OffsetDateTime now = OffsetDateTime.now();
        LoadedLeg loadedLeg = new LoadedLeg(load);
        for (ReadyTruck ready : preparation.trucks()) {
            Truck truck = ready.truck();
            var driver = truck.getMainDriver();
            DriverHosStatus hos = ready.hos();
            DriverPayPolicy pay = ready.pay();
            try {
                Route deadhead = route(
                        truck.getCurrentLocationLongitude(),
                        truck.getCurrentLocationLatitude(),
                        load.getOriginLocationLongitude(),
                        load.getOriginLocationLatitude());
                Route loaded = loadedLeg.get();
                Duration driveTime = deadhead.duration().plus(loaded.duration());
                OffsetDateTime departure =
                        load.getRequestedPickupDate().isAfter(now) ? load.getRequestedPickupDate() : now;
                OffsetDateTime eta = departure.plus(driveTime);
                if (eta.isAfter(load.getRequestedDeliveryDate())) {
                    missing.add("Tài xế " + driverName(driver)
                            + " không thể đến trước deadline giao hàng theo ETA định tuyến.");
                    continue;
                }
                int requiredDrivingMinutes = (int) Math.ceil(driveTime.toSeconds() / 60.0);
                int requiredOnDutyMinutes = requiredDrivingMinutes;
                if (hos.getTimeUntilBreakRequired() != null
                        && driveTime.compareTo(hos.getTimeUntilBreakRequired()) > 0) {
                    missing.add(
                            "Tài xế " + driverName(driver)
                                    + " cần nghỉ bắt buộc trước khi hết tuyến; chưa có dữ liệu thời lượng nghỉ/điểm dừng để tính lại ETA.");
                    continue;
                }
                if (hos.getDrivingMinutesRemaining() < requiredDrivingMinutes
                        || hos.getOnDutyMinutesRemaining() < requiredOnDutyMinutes
                        || hos.getCycleMinutesRemaining() < requiredDrivingMinutes) {
                    missing.add("HOS của tài xế " + driverName(driver) + " không đủ cho thời gian chạy tuyến đã tính.");
                    continue;
                }
                double totalMiles = deadhead.miles() + loaded.miles();
                BigDecimal payEstimate = estimatePay(pay, totalMiles);
                String evidence = objectMapper.writeValueAsString(Map.ofEntries(
                        Map.entry(
                                "source",
                                "configured_routing_api+loads+trucks+driver_hos_statuses+driver_pay_policies"),
                        Map.entry("retrievedAt", now.toString()),
                        Map.entry("routingBaseUrl", routingBaseUrl),
                        Map.entry("deadheadMiles", deadhead.miles()),
                        Map.entry("loadedMiles", loaded.miles()),
                        Map.entry("driveSeconds", driveTime.toSeconds()),
                        Map.entry("eta", eta.toString()),
                        Map.entry("hosUpdatedAt", hos.getLastUpdatedAt().toString()),
                        Map.entry("drivingMinutesRemaining", hos.getDrivingMinutesRemaining()),
                        Map.entry("onDutyMinutesRemaining", hos.getOnDutyMinutesRemaining()),
                        Map.entry("cycleMinutesRemaining", hos.getCycleMinutesRemaining()),
                        Map.entry("driverPayPolicyId", pay.getId().toString()),
                        Map.entry("driverPayEstimate", payEstimate),
                        Map.entry("driverPayCurrency", pay.getCurrency())));
                eligible.add(new Candidate(
                        truck,
                        deadhead.miles(),
                        totalMiles,
                        driveTime,
                        eta,
                        hos.getDrivingMinutesRemaining(),
                        payEstimate,
                        pay.getCurrency(),
                        BigDecimal.ZERO,
                        evidence,
                        "ETA " + eta + "; chạy rỗng " + oneDecimal(deadhead.miles())
                                + " mi; tổng tuyến " + oneDecimal(totalMiles) + " mi; chi phí lương ước tính "
                                + payEstimate + " " + pay.getCurrency() + " theo policy " + pay.getPolicyCode() + "."));
            } catch (Exception e) {
                missing.add("Không lấy được tuyến đường xác thực cho xe " + truck.getNumber() + ": " + safeMessage(e));
            }
        }
        List<String> currencies = eligible.stream()
                .map(Candidate::payCurrency)
                .distinct()
                .sorted()
                .toList();
        if (currencies.size() > 1) {
            missing.add("Không thể so sánh chi phí lương giữa các đơn vị tiền tệ " + String.join(", ", currencies)
                    + " vì chưa có nguồn tỷ giá được cấu hình.");
            return new Assessment(List.of(), List.copyOf(missing));
        }
        eligible = rank(eligible);
        int limit = requestedLimit == null || requestedLimit < 1 ? 5 : Math.min(requestedLimit, 20);
        if (eligible.size() > limit) {
            eligible = new ArrayList<>(eligible.subList(0, limit));
        }
        if (eligible.isEmpty() && missing.isEmpty()) {
            missing.add("Không có tài xế/xe nào đáp ứng đồng thời các điều kiện HOS, ETA và chi phí.");
        }
        if (!eligible.isEmpty()) {
            missing.add(
                    "Chưa có cấu hình nhiên liệu/tiêu hao xe; điểm xếp hạng hiện chỉ dùng lương tài xế, ETA và quãng chạy rỗng.");
        }
        return new Assessment(eligible, List.copyOf(new LinkedHashSet<>(missing)));
    }

    /** Origin-to-destination route, requested on first use and reused (or its failure rethrown) for every truck. */
    private final class LoadedLeg {
        private final Load load;
        private Route route;
        private Exception failure;

        private LoadedLeg(Load load) {
            this.load = load;
        }

        private Route get() throws Exception {
            if (route == null && failure == null) {
                try {
                    route = route(
                            load.getOriginLocationLongitude(),
                            load.getOriginLocationLatitude(),
                            load.getDestinationLocationLongitude(),
                            load.getDestinationLocationLatitude());
                } catch (Exception e) {
                    failure = e;
                }
            }
            if (failure != null) {
                throw failure;
            }
            return route;
        }
    }

    /** Default (driver-less) pay policy, read at most once per preparation and only when a driver has none. */
    private final class DefaultPolicy {
        private final LocalDate date;
        private boolean loaded;
        private DriverPayPolicy policy;

        private DefaultPolicy(LocalDate date) {
            this.date = date;
        }

        private DriverPayPolicy get() {
            if (!loaded) {
                policy = effectiveAt(payRepository.findDefaultPoliciesAt(date), date)
                        .orElse(null);
                loaded = true;
            }
            return policy;
        }
    }

    private static Optional<DriverPayPolicy> effectiveAt(List<DriverPayPolicy> ordered, LocalDate date) {
        return ordered.stream()
                .filter(p -> p.getEffectiveTo() == null || !p.getEffectiveTo().isBefore(date))
                .findFirst();
    }

    private Route route(double fromLon, double fromLat, double toLon, double toLat) throws Exception {
        String url = routingBaseUrl.replaceAll("/$", "") + "/route/v1/driving/" + fromLon + "," + fromLat + ";" + toLon
                + "," + toLat + "?overview=false&steps=false";
        String body = restClient.get().uri(URI.create(url)).retrieve().body(String.class);
        JsonNode root = body == null ? null : objectMapper.readTree(body);
        JsonNode route = root == null ? null : root.path("routes").path(0);
        if (route == null
                || route.isMissingNode()
                || !route.path("distance").isNumber()
                || !route.path("duration").isNumber()) {
            throw new IllegalStateException("dịch vụ không trả về distance/duration hợp lệ");
        }
        return new Route(route.path("distance").asDouble() / 1609.344, Duration.ofSeconds((long)
                Math.ceil(route.path("duration").asDouble())));
    }

    private static BigDecimal estimatePay(DriverPayPolicy policy, double miles) {
        if ("PER_MILE".equalsIgnoreCase(policy.getPayMethod()) && isPlannedMileageBasis(policy.getMileageBasis())) {
            return policy.getPerMileRate().multiply(BigDecimal.valueOf(miles)).setScale(2, RoundingMode.HALF_UP);
        }
        if ("PER_LOAD".equalsIgnoreCase(policy.getPayMethod()) && policy.getPerLoadRate() != null) {
            return policy.getPerLoadRate().setScale(2, RoundingMode.HALF_UP);
        }
        return null;
    }

    private static boolean hasSupportedPayBasis(DriverPayPolicy policy) {
        if ("PER_LOAD".equalsIgnoreCase(policy.getPayMethod())) {
            return policy.getPerLoadRate() != null;
        }
        return "PER_MILE".equalsIgnoreCase(policy.getPayMethod())
                && policy.getPerMileRate() != null
                && isPlannedMileageBasis(policy.getMileageBasis());
    }

    private static boolean isPlannedMileageBasis(String basis) {
        return basis != null
                && switch (basis.trim().toUpperCase(Locale.ROOT)) {
                    case "PLANNED", "PLANNED_MILES", "PLANNED_ALL_MILES" -> true;
                    default -> false;
                };
    }

    private static List<Candidate> rank(List<Candidate> candidates) {
        if (candidates.isEmpty()) {
            return candidates;
        }
        double minDistance = candidates.stream()
                .mapToDouble(Candidate::totalRouteMiles)
                .min()
                .orElse(0);
        double minHours = candidates.stream()
                .mapToDouble(c -> c.driveTime().toSeconds() / 3600.0)
                .min()
                .orElse(0);
        BigDecimal minPay = candidates.stream()
                .map(Candidate::driverPayEstimate)
                .min(Comparator.naturalOrder())
                .orElse(BigDecimal.ZERO);
        return candidates.stream()
                .map(c -> {
                    double distanceUtility = ratio(minDistance, c.totalRouteMiles());
                    double timeUtility = ratio(minHours, c.driveTime().toSeconds() / 3600.0);
                    double payUtility =
                            ratio(minPay.doubleValue(), c.driverPayEstimate().doubleValue());
                    BigDecimal score = BigDecimal.valueOf(
                                    (distanceUtility * .4 + timeUtility * .3 + payUtility * .3) * 100)
                            .setScale(2, RoundingMode.HALF_UP);
                    return new Candidate(
                            c.truck(),
                            c.deadheadMiles(),
                            c.totalRouteMiles(),
                            c.driveTime(),
                            c.eta(),
                            c.drivingMinutesRemaining(),
                            c.driverPayEstimate(),
                            c.payCurrency(),
                            score,
                            c.evidenceJson(),
                            c.reasoning());
                })
                .sorted(Comparator.comparing(Candidate::score)
                        .reversed()
                        .thenComparing(c -> c.truck().getNumber()))
                .toList();
    }

    public FeasibilityResult assessCandidateFeasibility(Load load, Truck truck) {
        if (truck == null) {
            return FeasibilityResult.failure("Xe không tồn tại");
        }
        if ("MAINTENANCE".equalsIgnoreCase(truck.getStatus())) {
            return FeasibilityResult.failure("Xe đang trong lịch bảo trì");
        }
        if (!"AVAILABLE".equalsIgnoreCase(truck.getStatus())) {
            return FeasibilityResult.failure("Xe không ở trạng thái AVAILABLE (hiện tại: " + truck.getStatus() + ")");
        }
        var driver = truck.getMainDriver();
        if (driver == null) {
            return FeasibilityResult.failure("Xe chưa có tài xế chính");
        }
        if (!"ACTIVE".equalsIgnoreCase(driver.getStatus())) {
            return FeasibilityResult.failure("Tài xế " + driverName(driver) + " không ở trạng thái ACTIVE");
        }
        OffsetDateTime now = OffsetDateTime.now();
        Optional<DriverHosStatus> hosOptional = hosRepository.findByEmployee_Id(driver.getId());
        DriverHosStatus hos = hosOptional.orElse(null);
        if (hos == null) {
            return FeasibilityResult.failure("Tài xế " + driverName(driver) + " chưa có bản ghi HOS");
        }
        if (hos.getLastUpdatedAt() == null
                || (hosMaxAge != null && hos.getLastUpdatedAt().isBefore(now.minus(hosMaxAge)))) {
            return FeasibilityResult.failure("Bản ghi HOS của tài xế " + driverName(driver) + " đã quá hạn");
        }
        if (Boolean.TRUE.equals(hos.getIsInViolation())) {
            return FeasibilityResult.failure("Tài xế " + driverName(driver) + " đang có vi phạm HOS");
        }
        if (hos.getDrivingMinutesRemaining() != null && hos.getDrivingMinutesRemaining() <= 0) {
            return FeasibilityResult.failure("Tài xế " + driverName(driver) + " không còn giờ lái khả dụng");
        }
        return FeasibilityResult.success();
    }

    private static double ratio(double best, double value) {
        if (best <= 0) {
            return value <= 0 ? 1 : 0;
        }
        return value <= 0 ? 0 : best / value;
    }

    private static boolean hasCoordinates(Double... values) {
        for (Double value : values) {
            if (value == null || !Double.isFinite(value)) {
                return false;
            }
        }
        return true;
    }

    private static String driverName(Employee e) {
        return ((e.getFirstName() == null ? "" : e.getFirstName()) + " "
                        + (e.getLastName() == null ? "" : e.getLastName()))
                .trim();
    }

    private static String oneDecimal(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).toPlainString();
    }

    private static String safeMessage(Exception e) {
        String message = e.getMessage();
        if (e.getCause() != null) {
            message = (message == null ? "" : message + " -> ") + e.getCause().getMessage();
        }
        if (message == null || message.isBlank()) {
            return "lỗi không xác định";
        }
        return message.replaceAll("https?://\\S+", "dịch vụ định tuyến");
    }

    private static Duration parseDuration(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Duration.parse(value.trim());
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
