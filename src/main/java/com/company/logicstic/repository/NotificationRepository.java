package com.company.logicstic.repository;

import com.company.logicstic.entity.Notification;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /**
     * Personal notifications of the caller plus legacy tenant-wide broadcasts.
     * A caller without an employee profile only sees broadcasts.
     */
    @Query("""
            SELECT n FROM Notification n
            WHERE n.recipientEmployeeId IS NULL
               OR (:employeeId IS NOT NULL AND n.recipientEmployeeId = :employeeId)
            """)
    Page<Notification> findVisible(@Param("employeeId") UUID employeeId, Pageable pageable);

    @Query("""
            SELECT n FROM Notification n
            WHERE n.id = :id
              AND (n.recipientEmployeeId IS NULL
                   OR (:employeeId IS NOT NULL AND n.recipientEmployeeId = :employeeId))
            """)
    Optional<Notification> findVisibleById(@Param("id") UUID id, @Param("employeeId") UUID employeeId);

    @Query(value = """
            SELECT r.notification_id FROM public.notification_reads r
            WHERE r.reader_key = :readerKey AND r.notification_id IN (:notificationIds)
            """, nativeQuery = true)
    List<UUID> findReadIds(@Param("readerKey") String readerKey,
                           @Param("notificationIds") Collection<UUID> notificationIds);

    @Query(value = """
            SELECT COUNT(*) > 0 FROM public.notification_reads r
            WHERE r.reader_key = :readerKey AND r.notification_id = :notificationId
            """, nativeQuery = true)
    boolean isRead(@Param("notificationId") UUID notificationId, @Param("readerKey") String readerKey);

    /**
     * Atomically records one read receipt per visible broadcast for this reader.
     * The unique primary key plus ON CONFLICT keep concurrent mark-all calls safe.
     */
    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO public.notification_reads (notification_id, reader_key)
            SELECT n.id, :readerKey FROM public.notifications n
            WHERE n.recipient_employee_id IS NULL
              AND NOT EXISTS (
                  SELECT 1 FROM public.notification_reads r
                  WHERE r.notification_id = n.id AND r.reader_key = :readerKey)
            ON CONFLICT (notification_id, reader_key) DO NOTHING
            """, nativeQuery = true)
    int markBroadcastsAsRead(@Param("readerKey") String readerKey);

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO public.notification_reads (notification_id, reader_key)
            SELECT n.id, :readerKey FROM public.notifications n
            WHERE n.recipient_employee_id = :employeeId
              AND NOT EXISTS (
                  SELECT 1 FROM public.notification_reads r
                  WHERE r.notification_id = n.id AND r.reader_key = :readerKey)
            ON CONFLICT (notification_id, reader_key) DO NOTHING
            """, nativeQuery = true)
    int markPersonalAsRead(@Param("employeeId") UUID employeeId,
                           @Param("readerKey") String readerKey);

    /** Keeps the legacy is_read column in sync for rows explicitly addressed to the caller. */
    @Transactional
    @Modifying
    @Query("""
            UPDATE Notification n SET n.isRead = true
            WHERE n.isRead = false AND n.recipientEmployeeId = :employeeId
            """)
    int markAddressedAsRead(@Param("employeeId") UUID employeeId);
}
