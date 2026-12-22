package com.company.logicstic.integration.lark.bot;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Settings of the bot that pushes notifications to Lark. Off by default.
 *
 * @param groupChatId "oc_..." id of the dispatch group; blank means personal messages only
 * @param appUrl base URL of the web app, used for the "open" button; blank hides the button
 * @param maxAge notifications older than this are never pushed, so switching the bot on does not
 *     replay history
 * @param leaseDuration how long one instance owns a delivery before another may retry it
 */
@ConfigurationProperties(prefix = "app.lark.bot")
public record LarkBotProperties(
        boolean enabled,
        String groupChatId,
        String appUrl,
        Duration maxAge,
        Duration leaseDuration,
        Integer batchSize,
        Integer maxAttempts) {

    /** Six doubling delays end within the hour in which Lark recognises a repeated message. */
    private static final int MAX_ATTEMPTS = 6;

    public LarkBotProperties {
        groupChatId = StringUtils.hasText(groupChatId) ? groupChatId.trim() : "";
        appUrl = StringUtils.hasText(appUrl) ? appUrl.trim().replaceAll("/+$", "") : "";
        maxAge = maxAge == null ? Duration.ofHours(24) : maxAge;
        leaseDuration = leaseDuration == null ? Duration.ofMinutes(2) : leaseDuration;
        batchSize = batchSize == null ? 20 : batchSize;
        maxAttempts = maxAttempts == null ? 5 : maxAttempts;
        if (!groupChatId.isEmpty() && !groupChatId.startsWith("oc_")) {
            throw new IllegalArgumentException("LARK_BOT_GROUP_CHAT_ID must be a Lark group id starting with oc_");
        }
        if (!appUrl.isEmpty()) {
            String scheme = URI.create(appUrl).getScheme();
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
                throw new IllegalArgumentException("LARK_BOT_APP_URL must be an http(s) URL");
            }
        }
        if (!maxAge.isPositive()
                || !leaseDuration.isPositive()
                || batchSize < 1
                || batchSize > 100
                || maxAttempts < 1
                || maxAttempts > MAX_ATTEMPTS) {
            throw new IllegalArgumentException("app.lark.bot limits are out of range");
        }
    }
}
