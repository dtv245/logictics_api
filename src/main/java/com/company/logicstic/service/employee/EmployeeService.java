package com.company.logicstic.service.employee;

import com.company.logicstic.common.ApiEnumVocabulary;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.employee.CreateEmployeeRequest;
import com.company.logicstic.dto.employee.EmployeeView;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.TenantRole;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.exception.ForbiddenException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.TenantRoleRepository;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final TenantRoleRepository roleRepository;

    public EmployeeService(EmployeeRepository employeeRepository, TenantRoleRepository roleRepository) {
        this.employeeRepository = employeeRepository;
        this.roleRepository = roleRepository;
    }

    public PagedResponse<EmployeeView> search(
            String search, String status, UUID roleId, int page, int pageSize, String orderBy, boolean descending) {
        Sort sort = com.company.logicstic.common.QuerySortPolicy.sort("employees", orderBy, descending);
        var pageable = com.company.logicstic.common.PaginationValidator.pageRequest(page, pageSize, sort);
        return PagedResponse.from(employeeRepository
                .search(search, ApiEnumVocabulary.filter(ApiEnumVocabulary.EMPLOYEES_STATUS, status), roleId, pageable)
                .map(EmployeeView::from));
    }

    public EmployeeView getById(UUID id) {
        return employeeRepository
                .findById(id)
                .map(EmployeeView::from)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + id));
    }

    /** Drivers are employee records distinguished by employee_type. */
    public PagedResponse<EmployeeView> searchDrivers(
            String search, String status, int page, int pageSize, String orderBy, boolean descending) {
        Sort sort = com.company.logicstic.common.QuerySortPolicy.sort("employees", orderBy, descending);
        var pageable = com.company.logicstic.common.PaginationValidator.pageRequest(page, pageSize, sort);
        return PagedResponse.from(employeeRepository
                .searchByEmployeeType(
                        search,
                        ApiEnumVocabulary.filter(ApiEnumVocabulary.EMPLOYEES_STATUS, status),
                        EmployeeType.DRIVER,
                        pageable)
                .map(EmployeeView::from));
    }

    @Transactional
    public EmployeeView create(CreateEmployeeRequest request) {
        if (employeeRepository.existsByEmail(request.email())) {
            throw ConflictException.forUniqueField(
                    "email", "Employee with email '" + request.email() + "' already exists");
        }

        Employee employee = new Employee();
        employee.setEmployeeType(EmployeeType.OFFICE_STAFF);
        applyFields(employee, request);
        return EmployeeView.from(employeeRepository.save(employee));
    }

    @Transactional
    public EmployeeView update(UUID id, CreateEmployeeRequest request) {
        Employee employee = employeeRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + id));
        if (!employee.getEmail().equals(request.email()) && employeeRepository.existsByEmail(request.email())) {
            throw ConflictException.forUniqueField("email", "Email '" + request.email() + "' is already in use");
        }
        applyFields(employee, request);
        return EmployeeView.from(employeeRepository.save(employee));
    }

    @Transactional
    public EmployeeView createDriver(CreateEmployeeRequest request) {
        if (employeeRepository.existsByEmail(request.email())) {
            throw ConflictException.forUniqueField(
                    "email", "Employee with email '" + request.email() + "' already exists");
        }
        Employee employee = new Employee();
        applyDriverFields(employee, request);
        return EmployeeView.from(employeeRepository.save(employee));
    }

    @Transactional
    public EmployeeView updateDriver(UUID id, CreateEmployeeRequest request) {
        Employee employee = employeeRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + id));
        if (!employee.getEmail().equals(request.email()) && employeeRepository.existsByEmail(request.email())) {
            throw ConflictException.forUniqueField("email", "Email '" + request.email() + "' is already in use");
        }
        applyDriverFields(employee, request);
        return EmployeeView.from(employeeRepository.save(employee));
    }

    @Transactional
    public void delete(UUID id) {
        if (!employeeRepository.existsById(id)) {
            throw new ResourceNotFoundException("Employee not found: " + id);
        }
        employeeRepository.deleteById(id);
    }

    private void applyFields(Employee employee, CreateEmployeeRequest req) {
        UUID currentRoleId =
                employee.getRole() == null ? null : employee.getRole().getId();
        if (!Objects.equals(currentRoleId, req.roleId()) && !isAdministrator()) {
            throw new ForbiddenException("Only administrators may change employee roles");
        }

        applyCommonFields(employee, req);
        if (req.roleId() != null) {
            TenantRole role = roleRepository
                    .findById(req.roleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + req.roleId()));
            if ("DRIVER".equalsIgnoreCase(role.getNormalizedName())) {
                throw new BadRequestException(
                        "DRIVER_ROLE_NOT_ASSIGNABLE",
                        "Drivers are employee records and cannot be assigned a system role");
            }
            employee.setRole(role);
        } else {
            employee.setRole(null);
        }
    }

    private boolean isAdministrator() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getAuthorities().stream()
                        .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    private void applyDriverFields(Employee employee, CreateEmployeeRequest req) {
        applyCommonFields(employee, req);
        employee.setEmployeeType(EmployeeType.DRIVER);
        employee.setRole(null);
    }

    private void applyCommonFields(Employee employee, CreateEmployeeRequest req) {
        employee.setEmail(req.email());
        employee.setFirstName(req.firstName());
        employee.setLastName(req.lastName());
        employee.setPhoneNumber(req.phoneNumber());
        employee.setSalaryType(ApiEnumVocabulary.require(ApiEnumVocabulary.EMPLOYEES_SALARY_TYPE, req.salaryType()));
        employee.setStatus(ApiEnumVocabulary.require(ApiEnumVocabulary.EMPLOYEES_STATUS, req.status()));
        employee.setJoinedDate(req.joinedDate());
        employee.setSalaryAmount(req.salaryAmount());
        employee.setSalaryCurrency(req.salaryCurrency());
        employee.setAddressLine1(req.addressLine1());
        employee.setAddressLine2(req.addressLine2());
        employee.setAddressCity(req.addressCity());
        employee.setAddressState(req.addressState());
        employee.setAddressZipCode(req.addressZipCode());
        employee.setAddressCountry(req.addressCountry());
    }
}
