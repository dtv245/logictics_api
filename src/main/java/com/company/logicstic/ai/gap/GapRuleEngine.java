package com.company.logicstic.ai.gap;

import com.company.logicstic.entity.Load;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/** Finds what a load still lacks before it can be planned. Each rule is one method below. */
@Component
public class GapRuleEngine {

    public record GapViolation(
            String ruleCode,
            String fieldName,
            String severity, // "BLOCKING", "WARNING"
            String questionTemplate,
            String proposedValue) {}

    private static final List<Function<Load, Optional<GapViolation>>> RULES = List.of(
            GapRuleEngine::originCoordinates,
            GapRuleEngine::destinationCoordinates,
            GapRuleEngine::originAddress,
            GapRuleEngine::destinationAddress,
            GapRuleEngine::appointmentOrder,
            GapRuleEngine::pickupSchedule,
            GapRuleEngine::deliverySchedule,
            GapRuleEngine::revenue,
            GapRuleEngine::hazmatDetails,
            GapRuleEngine::reeferNote,
            GapRuleEngine::dispatcher,
            GapRuleEngine::distance);

    public List<GapViolation> evaluate(Load load) {
        return load == null
                ? List.of()
                : RULES.stream()
                        .map(rule -> rule.apply(load))
                        .flatMap(Optional::stream)
                        .toList();
    }

    private static Optional<GapViolation> originCoordinates(Load load) {
        boolean broken = lacksCoordinates(load.getOriginLocationLatitude(), load.getOriginLocationLongitude());
        return violation(
                broken,
                "MISSING_ORIGIN_COORDINATES",
                "originLocationLatitude",
                "BLOCKING",
                "Điểm lấy hàng chưa có tọa độ GPS hợp lệ để tính toán lộ trình.");
    }

    private static Optional<GapViolation> destinationCoordinates(Load load) {
        boolean broken =
                lacksCoordinates(load.getDestinationLocationLatitude(), load.getDestinationLocationLongitude());
        return violation(
                broken,
                "MISSING_DESTINATION_COORDINATES",
                "destinationLocationLatitude",
                "BLOCKING",
                "Điểm giao hàng chưa có tọa độ GPS hợp lệ để tính toán lộ trình.");
    }

    private static Optional<GapViolation> originAddress(Load load) {
        boolean broken = isBlank(load.getOriginAddressCity()) || isBlank(load.getOriginAddressState());
        return violation(
                broken,
                "MISSING_ORIGIN_ADDRESS",
                "originAddressCity",
                "BLOCKING",
                "Vui lòng cung cấp đầy đủ thông tin thành phố và bang/tỉnh của điểm lấy hàng.");
    }

    private static Optional<GapViolation> destinationAddress(Load load) {
        boolean broken = isBlank(load.getDestinationAddressCity()) || isBlank(load.getDestinationAddressState());
        return violation(
                broken,
                "MISSING_DESTINATION_ADDRESS",
                "destinationAddressCity",
                "BLOCKING",
                "Vui lòng cung cấp đầy đủ thông tin thành phố và bang/tỉnh của điểm giao hàng.");
    }

    private static Optional<GapViolation> appointmentOrder(Load load) {
        boolean broken = load.getRequestedPickupDate() != null
                && load.getRequestedDeliveryDate() != null
                && load.getRequestedPickupDate().isAfter(load.getRequestedDeliveryDate());
        return violation(
                broken,
                "INVALID_APPOINTMENT_WINDOW",
                "requestedPickupDate",
                "BLOCKING",
                "Khung giờ lấy hàng đang muộn hơn khung giờ giao hàng. Vui lòng điều chỉnh lại lịch trình hợp lý.");
    }

    private static Optional<GapViolation> pickupSchedule(Load load) {
        boolean broken = load.getRequestedPickupDate() == null && load.getRequestedPickupBusinessDate() == null;
        return violation(
                broken,
                "MISSING_PICKUP_SCHEDULE",
                "requestedPickupDate",
                "BLOCKING",
                "Chuyến hàng chưa có ngày/giờ hẹn lấy hàng dự kiến.");
    }

    private static Optional<GapViolation> deliverySchedule(Load load) {
        boolean broken = load.getRequestedDeliveryDate() == null;
        return violation(
                broken,
                "MISSING_DELIVERY_SCHEDULE",
                "requestedDeliveryDate",
                "BLOCKING",
                "Chuyến hàng chưa có ngày/giờ hẹn giao hàng dự kiến.");
    }

    private static Optional<GapViolation> revenue(Load load) {
        boolean broken = load.getDeliveryCostAmount() == null
                || load.getDeliveryCostAmount().signum() <= 0;
        return violation(
                broken,
                "MISSING_REVENUE",
                "deliveryCostAmount",
                "BLOCKING",
                "Chuyến hàng chưa có giá cước/doanh thu (deliveryCostAmount) để tính toán hiệu quả biên lợi nhuận.");
    }

    private static Optional<GapViolation> hazmatDetails(Load load) {
        boolean broken = Boolean.TRUE.equals(load.getIsHazmat())
                && (isBlank(load.getHazmatClass()) || isBlank(load.getUnNumber()));
        return violation(
                broken,
                "HAZMAT_DETAILS_MISSING",
                "hazmatClass",
                "BLOCKING",
                "Chuyến hàng đánh dấu hàng nguy hiểm (Hazmat) nhưng chưa có thông tin phân loại (Hazmat Class) hoặc mã UN.");
    }

    /** The note asks for a refrigerated truck while the load is of another type. */
    private static Optional<GapViolation> reeferNote(Load load) {
        String notes = load.getNotes() == null ? "" : load.getNotes().toLowerCase(Locale.ROOT);
        boolean asksForReefer = notes.contains("reefer") || notes.contains("đông lạnh") || notes.contains("nhiệt độ");
        String loadType = load.getType();
        if (!asksForReefer || loadType == null || loadType.equalsIgnoreCase("reefer")) {
            return Optional.empty();
        }
        return Optional.of(new GapViolation(
                "NOTE_CONFLICT",
                "notes",
                "WARNING",
                "Ghi chú đơn hàng có yêu cầu xe đông lạnh nhưng loại chuyến hàng hiện tại là " + loadType + ".",
                "REEFER"));
    }

    private static Optional<GapViolation> dispatcher(Load load) {
        boolean broken = load.getAssignedDispatcher() == null;
        return violation(
                broken,
                "MISSING_DISPATCHER",
                "assignedDispatcher",
                "WARNING",
                "Chuyến hàng chưa được phân công cho người điều phối phụ trách.");
    }

    private static Optional<GapViolation> distance(Load load) {
        boolean broken = load.getDistance() == null || load.getDistance() <= 0.0;
        return violation(
                broken, "MISSING_DISTANCE", "distance", "WARNING", "Khoảng cách vận chuyển chưa được ước tính.");
    }

    private static Optional<GapViolation> violation(
            boolean broken, String ruleCode, String fieldName, String severity, String question) {
        return broken ? Optional.of(new GapViolation(ruleCode, fieldName, severity, question, null)) : Optional.empty();
    }

    /** A latitude and longitude of zero count as not set. */
    private static boolean lacksCoordinates(Double latitude, Double longitude) {
        return latitude == null || longitude == null || (Math.abs(latitude) < 0.0001 && Math.abs(longitude) < 0.0001);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
