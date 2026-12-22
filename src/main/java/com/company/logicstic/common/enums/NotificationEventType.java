package com.company.logicstic.common.enums;

/**
 * What produced a notification, so clients can route and group it without parsing the
 * title or message. Serialized as the enum name; new values may be added over time, so
 * clients must treat unknown values like {@link #GENERAL}.
 */
public enum NotificationEventType {
    /** Ad-hoc or legacy notification with no specific source. */
    GENERAL,
    /** A driver licence, health check, contract or insurance is about to expire. */
    DRIVER_DOCUMENT_EXPIRY,
    /** A load missed its delivery appointment. */
    LOAD_OVERDUE,
    /** A load is at risk of missing its delivery appointment. */
    LOAD_DELIVERY_RISK,
    /** An incident was reported on a load and is still open. */
    LOAD_EXCEPTION,
    /** Draft invoices are waiting to be completed or issued. */
    INVOICE_DRAFT_PENDING,
    /** A periodic report is ready to view. */
    REPORT_READY,
    /** A payroll period is about to close. */
    PAYROLL_REMINDER
}
