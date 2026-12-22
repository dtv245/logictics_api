package com.company.logicstic.service.customer;

import com.company.logicstic.common.ApiEnumVocabulary;
import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.QuerySortPolicy;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.customer.CreateCustomerRequest;
import com.company.logicstic.dto.customer.CustomerView;
import com.company.logicstic.entity.Customer;
import com.company.logicstic.exception.ConflictException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.mapper.CustomerMapper;
import com.company.logicstic.repository.CustomerRepository;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.LoadRepository;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final CustomerMapper customerMapper;
    private final LoadRepository loadRepository;
    private final InvoiceRepository invoiceRepository;

    public CustomerService(
            CustomerRepository customerRepository,
            CustomerMapper customerMapper,
            LoadRepository loadRepository,
            InvoiceRepository invoiceRepository) {
        this.customerRepository = customerRepository;
        this.customerMapper = customerMapper;
        this.loadRepository = loadRepository;
        this.invoiceRepository = invoiceRepository;
    }

    public PagedResponse<CustomerView> search(
            String search, String status, int page, int pageSize, String orderBy, boolean descending) {
        Sort sort = QuerySortPolicy.sort("customers", orderBy, descending);
        var pageable = PaginationValidator.pageRequest(page, pageSize, sort);
        return PagedResponse.from(customerRepository
                .search(search, ApiEnumVocabulary.filter(ApiEnumVocabulary.CUSTOMERS_STATUS, status), pageable)
                .map(customerMapper::toView));
    }

    public CustomerView getById(UUID id) {
        return customerRepository
                .findById(id)
                .map(customerMapper::toView)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + id));
    }

    @Transactional
    public CustomerView create(CreateCustomerRequest request) {
        Customer customer = customerMapper.toEntity(request);
        customer.setStatus(ApiEnumVocabulary.require(ApiEnumVocabulary.CUSTOMERS_STATUS, request.status()));
        applyContact(customer, request, null);
        return customerMapper.toView(customerRepository.save(customer));
    }

    @Transactional
    public CustomerView update(UUID id, CreateCustomerRequest request) {
        Customer customer = customerRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + id));
        customerMapper.updateEntity(request, customer);
        customer.setStatus(ApiEnumVocabulary.require(ApiEnumVocabulary.CUSTOMERS_STATUS, request.status()));
        applyContact(customer, request, id);
        return customerMapper.toView(customerRepository.save(customer));
    }

    /**
     * Code is stored trimmed and upper-cased (blank = none) and must be unique in the tenant;
     * contact fields are stored trimmed (blank = none).
     */
    private void applyContact(Customer customer, CreateCustomerRequest request, UUID currentId) {
        String code = blankToNull(request.code());
        code = code == null ? null : code.toUpperCase(Locale.ROOT);
        if (code != null
                && (currentId == null
                        ? customerRepository.existsByCode(code)
                        : customerRepository.existsByCodeAndIdNot(code, currentId))) {
            throw new ConflictException("CUSTOMER_CODE_TAKEN", "Another customer already uses code " + code);
        }
        customer.setCode(code);
        customer.setContactName(blankToNull(request.contactName()));
        customer.setContactPhone(blankToNull(request.contactPhone()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @Transactional
    public void delete(UUID id) {
        if (!customerRepository.existsById(id)) {
            throw new ResourceNotFoundException("Customer not found: " + id);
        }
        if (loadRepository.existsByCustomerId(id) || invoiceRepository.existsByCustomerId(id)) {
            throw new ConflictException(
                    "CUSTOMER_HAS_BUSINESS_HISTORY", "Customer cannot be deleted while loads or invoices refer to it");
        }
        customerRepository.deleteById(id);
    }
}
