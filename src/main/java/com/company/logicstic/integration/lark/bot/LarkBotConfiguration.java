package com.company.logicstic.integration.lark.bot;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on scheduling for the bot, independent of the driver expiry scan switch. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(prefix = "app.lark.bot", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(LarkBotProperties.class)
public class LarkBotConfiguration {
}
