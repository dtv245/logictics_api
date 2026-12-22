package com.company.logicstic.integration.lark.bot;

import java.util.UUID;

/**
 * One notification claimed for delivery, with everything needed to address and render it.
 *
 * @param attempt 1 for the first try
 * @param recipientId null for a tenant-wide broadcast
 * @param openId Lark id from the recipient's login mapping, null when never linked
 * @param email company address of an employed recipient, null otherwise
 */
public record LarkNotificationDelivery(
        UUID notificationId,
        int attempt,
        String title,
        String message,
        String severity,
        String eventType,
        String dedupeKey,
        UUID recipientId,
        String recipientName,
        String openId,
        String email) {

    /** The alert this notification belongs to; the same for every recipient of that alert. */
    String alertKey() {
        return dedupeKey == null ? notificationId.toString() : dedupeKey;
    }
}
