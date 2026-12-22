package com.company.logicstic.service.alert;

import java.time.Duration;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param lookback deadlines and incidents older than this no longer raise an alert, so enabling the
 *     scan on existing data does not flood anyone
 * @param draftInvoiceHour local hour from which the daily draft-invoice alert is created
 * @param draftInvoiceAge how old a draft must be to count
 */
@ConfigurationProperties(prefix = "app.alerts")
public record OperationalAlertProperties(
        boolean enabled,
        Duration lookback,
        Integer draftInvoiceHour,
        Duration draftInvoiceAge,
        ZoneId timeZone) {

    public OperationalAlertProperties {
        lookback = lookback == null ? Duration.ofDays(3) : lookback;
        draftInvoiceHour = draftInvoiceHour == null ? 8 : draftInvoiceHour;
        draftInvoiceAge = draftInvoiceAge == null ? Duration.ofHours(24) : draftInvoiceAge;
        timeZone = timeZone == null ? ZoneId.of("Asia/Ho_Chi_Minh") : timeZone;
        if (!lookback.isPositive() || draftInvoiceAge.isNegative()
                || draftInvoiceHour < 0 || draftInvoiceHour > 23) {
            throw new IllegalArgumentException("app.alerts limits are out of range");
        }
    }
}
