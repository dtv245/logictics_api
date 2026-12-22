package com.company.logicstic.service.system;

import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.notification.NotificationView;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Notification;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.NotificationRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional(readOnly = true)
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final EmployeeRepository employeeRepository;

    public NotificationService(NotificationRepository notificationRepository, EmployeeRepository employeeRepository) {
        this.notificationRepository = notificationRepository;
        this.employeeRepository = employeeRepository;
    }

    public PagedResponse<NotificationView> list(int page, int pageSize) {
        Caller caller = caller();
        var pageable = PaginationValidator.pageRequest(
                page, pageSize, Sort.by("createdDate").descending());
        Page<Notification> notifications = notificationRepository.findVisible(caller.employeeId(), pageable);
        Set<UUID> readIds = readIds(caller, notifications.getContent());
        return PagedResponse.from(notifications.map(
                notification -> NotificationView.from(notification, isRead(notification, caller, readIds))));
    }

    public NotificationView getById(UUID id) {
        Caller caller = caller();
        Notification notification = notificationRepository
                .findVisibleById(id, caller.employeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + id));
        return NotificationView.from(notification, isRead(notification, caller, Set.of()));
    }

    @Transactional
    public int markAllAsRead() {
        Caller caller = caller();
        int updated = notificationRepository.markBroadcastsAsRead(caller.readerKey());
        if (caller.employeeId() != null) {
            updated += notificationRepository.markPersonalAsRead(caller.employeeId(), caller.readerKey());
            notificationRepository.markAddressedAsRead(caller.employeeId());
        }
        return updated;
    }

    private boolean isRead(Notification notification, Caller caller, Set<UUID> readIds) {
        if (notification.getRecipientEmployeeId() == null) {
            if (readIds.contains(notification.getId())) {
                return true;
            }
            return notificationRepository.isRead(notification.getId(), caller.readerKey());
        }
        return Boolean.TRUE.equals(notification.getIsRead());
    }

    private Set<UUID> readIds(Caller caller, List<Notification> notifications) {
        List<UUID> ids = notifications.stream().map(Notification::getId).toList();
        if (ids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(notificationRepository.findReadIds(caller.readerKey(), ids));
    }

    /**
     * Resolves the authenticated caller and a stable per-reader key for read state.
     * Recipient identity is always derived server-side; query parameters are never
     * accepted as the basis for notification authorization.
     */
    private Caller caller() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        String subject;
        String email;
        if (authentication instanceof JwtAuthenticationToken jwt) {
            subject = jwt.getToken().getSubject();
            email = jwt.getToken().getClaimAsString("email");
        } else {
            subject = authentication.getName();
            email = authentication.getName();
        }
        UUID employeeId = null;
        if (StringUtils.hasText(email)) {
            try {
                employeeId = employeeRepository
                        .findByEmail(email)
                        .map(Employee::getId)
                        .orElse(null);
            } catch (IncorrectResultSizeDataAccessException ambiguous) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "IDENTITY_EMPLOYEE_MAPPING_AMBIGUOUS",
                        "Authenticated employee mapping is ambiguous");
            }
        }
        String readerKey = employeeId != null
                ? "employee:" + employeeId
                : "principal:" + (StringUtils.hasText(subject) ? subject : email);
        return new Caller(employeeId, readerKey);
    }

    private record Caller(UUID employeeId, String readerKey) {}
}
