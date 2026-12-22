package com.company.logicstic.integration.lark.bot;

import com.company.logicstic.common.enums.NotificationEventType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Renders a notification as a Lark card (JSON 2.0). */
final class LarkNotificationCard {

    /** Keeps the card far below Lark's 30 KB limit whatever the notification contains. */
    private static final int MAX_TEXT = 2000;

    private static final Pattern LOAD_ALERT =
            Pattern.compile("^load-[a-z]+:([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})(?::.*)?$");

    private LarkNotificationCard() {}

    /** @param inGroup true for the shared group, where the reader is not the person concerned */
    static Map<String, Object> render(LarkNotificationDelivery delivery, boolean inGroup, String appUrl) {
        List<Object> elements = new ArrayList<>();
        boolean driverDocument =
                NotificationEventType.DRIVER_DOCUMENT_EXPIRY.name().equals(delivery.eventType());
        if (inGroup && driverDocument && delivery.recipientName() != null) {
            elements.add(text("Tài xế: " + delivery.recipientName()));
        }
        elements.add(text(delivery.message()));
        if (!appUrl.isEmpty()) {
            path(delivery, inGroup)
                    .ifPresent(path -> elements.add(Map.of(
                            "tag",
                            "button",
                            "type",
                            "primary",
                            "text",
                            plainText("Mở trong LogisticsX"),
                            "behaviors",
                            List.of(Map.of("type", "open_url", "default_url", appUrl + path)))));
        }
        return Map.of(
                "schema", "2.0",
                "header", Map.of("title", plainText(delivery.title()), "template", colour(delivery.severity())),
                "body", Map.of("elements", elements));
    }

    // Titles and messages contain text typed by users. plain_text shows it literally, so it cannot
    // add links or mention people the way markdown would.
    private static Map<String, Object> text(String content) {
        return Map.of("tag", "div", "text", plainText(content));
    }

    private static Map<String, Object> plainText(String content) {
        String value = content.length() <= MAX_TEXT ? content : content.substring(0, MAX_TEXT) + "…";
        return Map.of("tag", "plain_text", "content", value);
    }

    private static Optional<String> path(LarkNotificationDelivery delivery, boolean inGroup) {
        if (delivery.dedupeKey() != null) {
            Matcher load = LOAD_ALERT.matcher(delivery.dedupeKey());
            if (load.matches()) {
                return Optional.of("/loads/show/" + load.group(1));
            }
        }
        if (NotificationEventType.INVOICE_DRAFT_PENDING.name().equals(delivery.eventType())) {
            return Optional.of("/invoices");
        }
        // Drivers do not sign in to the web app, so only the office gets the link.
        if (inGroup
                && delivery.recipientId() != null
                && NotificationEventType.DRIVER_DOCUMENT_EXPIRY.name().equals(delivery.eventType())) {
            return Optional.of("/drivers/" + delivery.recipientId());
        }
        return Optional.empty();
    }

    private static String colour(String severity) {
        return switch (severity == null ? "" : severity) {
            case "CRITICAL" -> "red";
            case "HIGH" -> "orange";
            case "MEDIUM" -> "yellow";
            default -> "blue";
        };
    }
}
