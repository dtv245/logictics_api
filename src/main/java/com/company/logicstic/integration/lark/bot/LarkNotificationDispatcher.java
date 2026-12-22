package com.company.logicstic.integration.lark.bot;

import com.company.logicstic.common.enums.NotificationEventType;
import com.company.logicstic.integration.lark.bot.LarkBotClient.Channel;
import com.company.logicstic.integration.lark.bot.LarkBotException.Reason;
import com.company.logicstic.integration.lark.event.LarkEventTenantScope;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Pushes new in-app notifications to Lark: to the person when the bot can reach them, otherwise to
 * the dispatch group.
 *
 * <p>One Lark application and one group are configured, so only the tenant that Lark is bound to
 * ({@code app.lark.default-tenant-id}) is served; other tenants' notifications never leave the app.
 */
@Component
@ConditionalOnProperty(prefix = "app.lark.bot", name = "enabled", havingValue = "true")
public class LarkNotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(LarkNotificationDispatcher.class);
    private static final Duration FIRST_RETRY = Duration.ofMinutes(1);

    /** Personal alerts the dispatch group may see; anything else (payroll, reports) stays private. */
    private static final Set<String> SHAREABLE = Set.of(
            NotificationEventType.DRIVER_DOCUMENT_EXPIRY.name(),
            NotificationEventType.LOAD_OVERDUE.name(),
            NotificationEventType.LOAD_DELIVERY_RISK.name(),
            NotificationEventType.LOAD_EXCEPTION.name(),
            NotificationEventType.INVOICE_DRAFT_PENDING.name());

    private final LarkNotificationDeliveryStore store;
    private final LarkBotClient client;
    private final LarkBotProperties properties;
    private final LarkEventTenantScope tenant;

    public LarkNotificationDispatcher(
            LarkNotificationDeliveryStore store,
            LarkBotClient client,
            LarkBotProperties properties,
            LarkEventTenantScope tenant) {
        this.store = store;
        this.client = client;
        this.properties = properties;
        this.tenant = tenant;
    }

    @Scheduled(
            fixedDelayString = "${app.lark.bot.poll-interval:PT30S}",
            initialDelayString = "${app.lark.bot.poll-interval:PT30S}")
    public void dispatch() {
        try {
            tenant.within(() -> {
                deliverDue();
                return null;
            });
        } catch (RuntimeException ex) {
            // Messages of data-access exceptions may contain notification text; log the type only.
            log.error(
                    "Lark bot delivery unavailable, errorType={}", ex.getClass().getSimpleName());
        }
    }

    private void deliverDue() {
        store.enqueueRecent(properties.maxAge());
        for (int sent = 0; sent < properties.batchSize(); sent++) {
            Optional<LarkNotificationDelivery> next = store.claimNext(properties.leaseDuration());
            if (next.isEmpty() || !deliver(next.get())) {
                return;
            }
        }
    }

    /** @return false when Lark is temporarily unavailable and the rest of the batch should wait */
    private boolean deliver(LarkNotificationDelivery delivery) {
        if (delivery.attempt() > properties.maxAttempts()) {
            // Earlier attempts ended without recording a result, for example in a crash.
            store.failed(delivery.notificationId(), "ATTEMPTS_EXHAUSTED");
            return true;
        }
        try {
            if (!sendToPerson(delivery)) {
                sendToGroup(delivery);
            }
            return true;
        } catch (LarkBotException ex) {
            boolean retry = ex.reason() == Reason.RETRY && delivery.attempt() < properties.maxAttempts();
            if (retry) {
                Duration delay = FIRST_RETRY.multipliedBy(1L << (delivery.attempt() - 1));
                store.retryLater(delivery.notificationId(), delay, ex.code());
            } else {
                store.failed(delivery.notificationId(), ex.code());
            }
            log.warn(
                    "Lark notification not delivered: notificationId={}, code={}, attempt={}, retry={}",
                    delivery.notificationId(),
                    ex.code(),
                    delivery.attempt(),
                    retry);
            return ex.reason() != Reason.RETRY;
        }
    }

    private boolean sendToPerson(LarkNotificationDelivery delivery) {
        Map<Channel, String> addresses = new LinkedHashMap<>();
        if (delivery.openId() != null) {
            addresses.put(Channel.OPEN_ID, delivery.openId());
        }
        if (delivery.email() != null) {
            addresses.put(Channel.EMAIL, delivery.email());
        }
        for (var address : addresses.entrySet()) {
            try {
                send(delivery, address.getKey(), address.getValue());
                return true;
            } catch (LarkBotException ex) {
                if (ex.reason() != Reason.UNREACHABLE) {
                    throw ex;
                }
            }
        }
        return false;
    }

    private void sendToGroup(LarkNotificationDelivery delivery) {
        if (delivery.recipientId() != null && !SHAREABLE.contains(delivery.eventType())) {
            store.skipped(delivery.notificationId(), "RECIPIENT_NOT_ON_LARK");
        } else if (properties.groupChatId().isEmpty()) {
            store.skipped(delivery.notificationId(), "GROUP_NOT_CONFIGURED");
        } else if (!store.reserveGroupMessage(delivery)) {
            store.skipped(delivery.notificationId(), "GROUP_ALREADY_NOTIFIED");
        } else {
            send(delivery, Channel.GROUP, properties.groupChatId());
        }
    }

    private void send(LarkNotificationDelivery delivery, Channel channel, String receiver) {
        var card = LarkNotificationCard.render(delivery, channel == Channel.GROUP, properties.appUrl());
        String requestKey = delivery.notificationId() + "-" + channel.ordinal();
        store.sent(delivery.notificationId(), channel, client.send(channel, receiver, card, requestKey));
    }
}
