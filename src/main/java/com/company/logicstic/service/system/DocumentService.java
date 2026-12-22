package com.company.logicstic.service.system;

import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.QuerySortPolicy;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.document.DocumentView;
import com.company.logicstic.entity.Document;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.DocumentRepository;
import com.company.logicstic.service.driver.DriverExpiryStatusCalculator;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final DriverExpiryStatusCalculator expiry;

    public PagedResponse<DocumentView> search(
            String type,
            String status,
            UUID loadId,
            UUID truckId,
            UUID employeeId,
            int page,
            int pageSize,
            String orderBy,
            boolean descending) {
        Sort sort = QuerySortPolicy.sort("documents", orderBy, descending);
        var pageable = PaginationValidator.pageRequest(page, pageSize, sort);
        return PagedResponse.from(documentRepository
                .search(type, status, loadId, truckId, employeeId, pageable)
                .map(this::view));
    }

    public DocumentView getById(UUID id) {
        return documentRepository
                .findById(id)
                .map(this::view)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found: " + id));
    }

    @Transactional
    public void delete(UUID id) {
        if (!documentRepository.existsById(id)) {
            throw new ResourceNotFoundException("Document not found: " + id);
        }
        documentRepository.deleteById(id);
    }

    private DocumentView view(Document document) {
        return DocumentView.from(document, expiry.status(document.getExpiryDate()));
    }
}
