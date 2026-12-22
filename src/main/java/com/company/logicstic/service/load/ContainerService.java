package com.company.logicstic.service.load;

import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.QuerySortPolicy;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.container.ContainerView;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.ContainerRepository;
import com.company.logicstic.repository.TerminalRepository;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ContainerService {

    private final ContainerRepository containerRepository;
    private final TerminalRepository terminalRepository;

    public ContainerService(ContainerRepository containerRepository, TerminalRepository terminalRepository) {
        this.containerRepository = containerRepository;
        this.terminalRepository = terminalRepository;
    }

    public PagedResponse<ContainerView> search(UUID currentTerminalId, int page, int pageSize,
                                               String orderBy, boolean descending) {
        if (currentTerminalId != null && !terminalRepository.existsById(currentTerminalId)) {
            throw new ResourceNotFoundException("Terminal not found: " + currentTerminalId);
        }
        Sort sort = QuerySortPolicy.sort("containers", orderBy, descending);
        Pageable pageable = PaginationValidator.pageRequest(page, pageSize, sort);
        return PagedResponse.from(containerRepository.search(currentTerminalId, pageable).map(ContainerView::from));
    }
}
