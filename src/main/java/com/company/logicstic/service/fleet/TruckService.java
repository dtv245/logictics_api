package com.company.logicstic.service.fleet;

import com.company.logicstic.common.ApiEnumVocabulary;
import com.company.logicstic.common.ExpectedVersionGuard;
import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.QuerySortPolicy;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.truck.CreateTruckRequest;
import com.company.logicstic.dto.truck.TruckView;
import com.company.logicstic.dto.truck.UpdateTruckRequest;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.TruckRepository;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TruckService {

    private final TruckRepository truckRepository;
    private final EmployeeRepository employeeRepository;

    public TruckService(TruckRepository truckRepository, EmployeeRepository employeeRepository) {
        this.truckRepository = truckRepository;
        this.employeeRepository = employeeRepository;
    }

    public PagedResponse<TruckView> search(
            String search, String status, String type, int page, int pageSize, String orderBy, boolean descending) {
        Sort sort = QuerySortPolicy.sort("trucks", orderBy, descending);
        var pageable = PaginationValidator.pageRequest(page, pageSize, sort);
        return PagedResponse.from(truckRepository
                .search(
                        search,
                        ApiEnumVocabulary.filter(ApiEnumVocabulary.TRUCKS_STATUS, status),
                        ApiEnumVocabulary.filter(ApiEnumVocabulary.TRUCKS_TYPE, type),
                        pageable)
                .map(TruckView::from));
    }

    public TruckView getById(UUID id) {
        return truckRepository
                .findById(id)
                .map(TruckView::from)
                .orElseThrow(() -> new ResourceNotFoundException("Truck not found: " + id));
    }

    @Transactional
    public TruckView create(CreateTruckRequest request) {
        if (truckRepository.existsByNumber(request.number())) {
            throw ConflictException.forUniqueField(
                    "number", "Truck with number '" + request.number() + "' already exists");
        }
        Truck truck = new Truck();
        applyFields(truck, request);
        return TruckView.from(truckRepository.save(truck));
    }

    @Transactional
    public TruckView update(UUID id, UpdateTruckRequest command) {
        Truck truck =
                truckRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Truck not found: " + id));
        ExpectedVersionGuard.require(command == null ? null : command.expectedVersion(), truck.getVersion());
        CreateTruckRequest request = command.toCreateRequest();
        if (!truck.getNumber().equals(request.number()) && truckRepository.existsByNumber(request.number())) {
            throw ConflictException.forUniqueField(
                    "number", "Truck with number '" + request.number() + "' already exists");
        }
        applyFields(truck, request);
        return TruckView.from(truckRepository.saveAndFlush(truck));
    }

    @Transactional
    public void delete(UUID id) {
        if (!truckRepository.existsById(id)) {
            throw new ResourceNotFoundException("Truck not found: " + id);
        }
        truckRepository.deleteById(id);
    }

    private Employee requireDriver(UUID id) {
        Employee employee = employeeRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Driver not found: " + id));
        if (employee.getEmployeeType() != EmployeeType.DRIVER) {
            throw new ResourceNotFoundException("Driver not found: " + id);
        }
        return employee;
    }

    private void applyFields(Truck truck, CreateTruckRequest req) {
        truck.setNumber(req.number());
        truck.setType(ApiEnumVocabulary.require(ApiEnumVocabulary.TRUCKS_TYPE, req.type()));
        truck.setVehicleCapacity(req.vehicleCapacity());
        truck.setStatus(ApiEnumVocabulary.require(ApiEnumVocabulary.TRUCKS_STATUS, req.status()));
        truck.setMake(req.make());
        truck.setModel(req.model());
        truck.setYear(req.year());
        truck.setVin(req.vin());
        truck.setLicensePlate(req.licensePlate());
        truck.setLicensePlateState(req.licensePlateState());
        truck.setIsHazmatPlacarded(req.isHazmatPlacarded() != null ? req.isHazmatPlacarded() : false);
        truck.setAdrEquipmentIsAdrCertified(
                req.adrEquipmentIsAdrCertified() != null ? req.adrEquipmentIsAdrCertified() : false);
        truck.setAdrEquipmentAllowedClasses(
                req.adrEquipmentAllowedClasses() != null ? req.adrEquipmentAllowedClasses() : "");
        truck.setAdrEquipmentOrangePlateNumber(req.adrEquipmentOrangePlateNumber());

        if (req.mainDriverId() != null) {
            truck.setMainDriver(requireDriver(req.mainDriverId()));
        } else {
            truck.setMainDriver(null);
        }

        if (req.secondaryDriverId() != null) {
            truck.setSecondaryDriver(requireDriver(req.secondaryDriverId()));
        } else {
            truck.setSecondaryDriver(null);
        }
    }
}
