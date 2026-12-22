package com.company.logicstic.service.driver;

import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.Texts;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.driverprofile.CreateDriverAccidentRequest;
import com.company.logicstic.dto.driverprofile.DriverAccidentDetails;
import com.company.logicstic.dto.driverprofile.DriverAccidentView;
import com.company.logicstic.dto.driverprofile.UpdateDriverAccidentRequest;
import com.company.logicstic.entity.AccidentReport;
import com.company.logicstic.entity.Document;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.mapper.DriverAccidentMapper;
import com.company.logicstic.repository.AccidentReportProfileRepository;
import com.company.logicstic.repository.DocumentRepository;
import com.company.logicstic.repository.TripDriverAssignmentRepository;
import com.company.logicstic.repository.TruckRepository;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class DriverAccidentService {
    private static final String CANCELLED = "CANCELLED";
    private static final Set<String> DOCUMENT_TYPES = Set.of("ACCIDENT_REPORT", "ACCIDENT_PHOTO", "POLICE_REPORT");

    private final AccidentReportProfileRepository accidents;
    private final DriverLookup drivers;
    private final TruckRepository trucks;
    private final DocumentRepository documents;
    private final TripDriverAssignmentRepository assignments;
    private final DriverAccidentMapper mapper;

    public PagedResponse<DriverAccidentView> list(
            UUID driverId, int page, int pageSize, String orderBy, boolean descending) {
        drivers.require(driverId);
        Sort sort = Sort.by(descending ? Sort.Direction.DESC : Sort.Direction.ASC, sortProperty(orderBy));
        var result = accidents.findByDriver_IdAndStatusNot(
                driverId, CANCELLED, PaginationValidator.pageRequest(page, pageSize, sort));
        Map<UUID, List<UUID>> documentIds = documentIds(
                result.getContent().stream().map(AccidentReport::getId).toList());
        return PagedResponse.from(
                result.map(accident -> mapper.toView(accident, documentIds.getOrDefault(accident.getId(), List.of()))));
    }

    public DriverAccidentView get(UUID driverId, UUID accidentId) {
        drivers.require(driverId);
        AccidentReport accident = requireAccident(driverId, accidentId);
        return mapper.toView(accident, documentIds(List.of(accidentId)).getOrDefault(accidentId, List.of()));
    }

    @Transactional
    public DriverAccidentView create(UUID driverId, CreateDriverAccidentRequest request) {
        Employee driver = drivers.requireForUpdate(driverId);
        AccidentReport accident = new AccidentReport();
        accident.setDriver(driver);
        return save(accident, driverId, request, request.status() == null ? "REPORTED" : request.status());
    }

    @Transactional
    public DriverAccidentView update(UUID driverId, UUID accidentId, UpdateDriverAccidentRequest request) {
        Employee driver = drivers.requireForUpdate(driverId);
        AccidentReport accident = requireAccident(driverId, accidentId);
        accident.setDriver(driver);
        return save(accident, driverId, request, request.status());
    }

    @Transactional
    public void cancel(UUID driverId, UUID accidentId) {
        drivers.requireForUpdate(driverId);
        AccidentReport accident = requireAccident(driverId, accidentId);
        accident.setStatus(CANCELLED);
        accidents.saveAndFlush(accident);
    }

    private void apply(AccidentReport accident, UUID driverId, DriverAccidentDetails details, String status) {
        validateCrossFields(details);
        Truck truck = trucks.findById(details.truckId())
                .orElseThrow(() -> new ResourceNotFoundException("Truck not found: " + details.truckId()));
        Trip trip = resolveAssignedTrip(driverId, details.tripId(), details.accidentDateTime());
        if (trip != null && trip.getTruck() != null && !trip.getTruck().getId().equals(details.truckId())) {
            throw new BadRequestException("ACCIDENT_TRUCK_MISMATCH", "The truck must match the linked trip");
        }
        accident.setTruck(truck);
        accident.setTrip(trip);
        accident.setAccidentType(details.accidentType().trim().toUpperCase(Locale.ROOT));
        accident.setSeverity(details.severity().trim().toUpperCase(Locale.ROOT));
        accident.setAccidentDateTime(details.accidentDateTime());
        accident.setLatitude(details.latitude());
        accident.setLongitude(details.longitude());
        accident.setAddress(Texts.blankToNull(details.address()));
        accident.setDescription(Texts.blankToNull(details.description()));
        accident.setWeatherConditions(Texts.blankToNull(details.weatherConditions()));
        accident.setRoadConditions(Texts.blankToNull(details.roadConditions()));
        accident.setAnyInjuries(details.anyInjuries());
        accident.setNumberOfInjuries(details.numberOfInjuries());
        accident.setInjuryDescription(Texts.blankToNull(details.injuryDescription()));
        accident.setVehicleDamaged(details.vehicleDamaged());
        accident.setVehicleDamageDescription(Texts.blankToNull(details.vehicleDamageDescription()));
        accident.setEstimatedDamageCost(details.estimatedDamageCost());
        accident.setVehicleDrivable(details.vehicleDrivable());
        accident.setPoliceReportFiled(details.policeReportFiled());
        accident.setPoliceReportNumber(Texts.blankToNull(details.policeReportNumber()));
        accident.setInsuranceNotified(details.insuranceNotified());
        accident.setInsuranceNotifiedAt(details.insuranceNotifiedAt());
        accident.setInsuranceClaimNumber(Texts.blankToNull(details.insuranceClaimNumber()));
        accident.setStatus(status.trim().toUpperCase(Locale.ROOT));
    }

    private static void validateCrossFields(DriverAccidentDetails details) {
        if (!details.anyInjuries() && details.numberOfInjuries() != null && details.numberOfInjuries() > 0) {
            throw new BadRequestException("INVALID_INJURY_DETAILS", "Injury count requires anyInjuries to be true");
        }
        if (!details.vehicleDamaged()
                && details.estimatedDamageCost() != null
                && details.estimatedDamageCost().signum() > 0) {
            throw new BadRequestException("INVALID_DAMAGE_DETAILS", "Damage cost requires vehicleDamaged to be true");
        }
        if (!details.policeReportFiled()
                && details.policeReportNumber() != null
                && !details.policeReportNumber().isBlank()) {
            throw new BadRequestException(
                    "INVALID_POLICE_REPORT_DETAILS", "Police report number requires a filed report");
        }
        if (!details.insuranceNotified() && details.insuranceNotifiedAt() != null) {
            throw new BadRequestException(
                    "INVALID_INSURANCE_DETAILS", "Insurance notification time requires insuranceNotified to be true");
        }
    }

    private DriverAccidentView save(
            AccidentReport accident, UUID driverId, DriverAccidentDetails details, String status) {
        apply(accident, driverId, details, status);
        accidents.saveAndFlush(accident);
        attachDocument(accident, driverId, details.documentId());
        documents.flush();
        return mapper.toView(
                accident, documentIds(List.of(accident.getId())).getOrDefault(accident.getId(), List.of()));
    }

    private Trip resolveAssignedTrip(UUID driverId, UUID tripId, OffsetDateTime at) {
        if (tripId == null) {
            return null;
        }
        return assignments.findActiveAssignmentsForDriver(driverId, at).stream()
                .filter(assignment -> assignment.getTrip().getId().equals(tripId))
                .map(assignment -> assignment.getTrip())
                .findFirst()
                .orElseThrow(() -> new BadRequestException(
                        "DRIVER_NOT_ASSIGNED_TO_TRIP",
                        "The trip must be assigned to this driver at the accident time"));
    }

    private void attachDocument(AccidentReport accident, UUID driverId, UUID documentId) {
        if (documentId == null) {
            return;
        }
        Document document = documents
                .findByIdAndEmployee_Id(documentId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver document not found: " + documentId));
        String type =
                document.getType() == null ? "" : document.getType().trim().toUpperCase(Locale.ROOT);
        if (!DOCUMENT_TYPES.contains(type)) {
            throw new BadRequestException(
                    "INVALID_DRIVER_DOCUMENT_TYPE",
                    "Linked document must be an accident report, accident photo, or police report");
        }
        if (document.getAccidentReport() != null
                && !document.getAccidentReport().getId().equals(accident.getId())) {
            throw new ConflictException("DOCUMENT_ALREADY_LINKED", "Document is already linked to another accident");
        }
        document.setAccidentReport(accident);
        documents.save(document);
    }

    private Map<UUID, List<UUID>> documentIds(Collection<UUID> accidentIds) {
        if (accidentIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, List<UUID>> result = new HashMap<>();
        for (Object[] row : accidents.findDocumentIdsByAccidentReportIds(accidentIds)) {
            UUID accidentId = (UUID) row[0];
            UUID documentId = (UUID) row[1];
            result.computeIfAbsent(accidentId, ignored -> new ArrayList<>()).add(documentId);
        }
        return result;
    }

    private AccidentReport requireAccident(UUID driverId, UUID accidentId) {
        return accidents
                .findByIdAndDriver_Id(accidentId, driverId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver accident not found: " + accidentId));
    }

    private static String sortProperty(String field) {
        return switch (field == null ? "accidentDateTime" : field) {
            case "id" -> "id";
            case "accidentDateTime" -> "accidentDateTime";
            case "accidentType" -> "accidentType";
            case "severity" -> "severity";
            case "status" -> "status";
            case "createdAt" -> "createdAt";
            default -> throw new BadRequestException("INVALID_SORT_FIELD", "Choose a supported accident sort field");
        };
    }
}
