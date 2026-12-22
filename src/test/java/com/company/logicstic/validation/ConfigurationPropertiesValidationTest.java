package com.company.logicstic.validation;

import com.company.logicstic.ai.config.AiDispatchConfiguration;
import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.tenancy.TenancyProperties;
import com.company.logicstic.integration.lark.config.LarkProperties;
import com.company.logicstic.integration.lark.event.LarkEventProcessingProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationPropertiesBindException;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigurationPropertiesValidationTest {

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties({
            TenancyProperties.class,
            LarkProperties.class,
            LarkEventProcessingProperties.class,
            AiProperties.class
    })
    static class TestConfig {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class, AiDispatchConfiguration.class);

    @Test
    void disabledLarkStartsWithoutSecrets() {
        runner.withPropertyValues("app.lark.enabled=false", "app.lark.jwt-secret=")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    assertNotNull(context.getBean(LarkProperties.class));
                });
    }

    @Test
    void enabledLarkFailsFastWithoutJwtSecret() {
        runner.withPropertyValues("app.lark.enabled=true", "app.lark.jwt-secret=")
                .run(context -> {
                    assertNotNull(context.getStartupFailure());
                    assertTrue(rootMessage(context.getStartupFailure()).contains("at least 32 UTF-8 bytes"));
                });
    }

    @Test
    void enabledLarkRejectsShortJwtSecret() {
        runner.withPropertyValues("app.lark.enabled=true", "app.lark.jwt-secret=too-short")
                .run(context -> {
                    assertNotNull(context.getStartupFailure());
                    assertTrue(rootMessage(context.getStartupFailure()).contains("at least 32 UTF-8 bytes"));
                });
    }

    @Test
    void enabledLarkRejectsSharedDefaultJwtSecret() {
        runner.withPropertyValues("app.lark.enabled=true",
                        "app.lark.jwt-secret=logistics-lark-default-secret-key-please-change-me")
                .run(context -> {
                    assertNotNull(context.getStartupFailure());
                    assertTrue(rootMessage(context.getStartupFailure()).contains("defaults are forbidden"));
                });
    }

    @Test
    void enabledLarkAcceptsStrongJwtSecret() {
        runner.withPropertyValues("app.lark.enabled=true",
                        "app.lark.jwt-secret=a-strong-test-secret-with-at-least-32-bytes")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    assertEquals(true, context.getBean(LarkProperties.class).enabled());
                });
    }

    private String rootMessage(Throwable failure) {
        Throwable current = failure;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return String.valueOf(current.getMessage());
    }


    @Test
    void defaultConfigurationPropertiesBindSuccessfully() {
        runner.run(context -> {
            assertNull(context.getStartupFailure());
            assertNotNull(context.getBean(TenancyProperties.class));
            assertNotNull(context.getBean(LarkEventProcessingProperties.class));
            assertNotNull(context.getBean(AiProperties.class));
        });
    }

    @Test
    void tenancyPoolRejectsNonPositivePoolSize() {
        runner.withPropertyValues("app.tenancy.pool.maximum-pool-size=0")
                .run(context -> {
                    Throwable failure = context.getStartupFailure();
                    assertNotNull(failure);
                    assertTrue(failure instanceof ConfigurationPropertiesBindException
                            || failure.getCause() instanceof ConfigurationPropertiesBindException
                            || failure.getMessage().contains("maximumPoolSize"));
                });
    }

    @Test
    void larkEventProcessingRejectsBatchSizeExceedingMaximum() {
        runner.withPropertyValues("app.lark.events.batch-size=200")
                .run(context -> {
                    Throwable failure = context.getStartupFailure();
                    assertNotNull(failure);
                    assertTrue(failure instanceof ConfigurationPropertiesBindException
                            || failure.getCause() instanceof ConfigurationPropertiesBindException
                            || failure.getMessage().contains("batchSize"));
                });
    }

    @Test
    void aiDispatchRejectsInvalidTemperature() {
        runner.withPropertyValues("ai.dispatch.temperature=3.5")
                .run(context -> {
                    Throwable failure = context.getStartupFailure();
                    assertNotNull(failure);
                    assertTrue(failure instanceof ConfigurationPropertiesBindException
                            || failure.getCause() instanceof ConfigurationPropertiesBindException
                            || failure.getMessage().contains("temperature"));
                });
    }
}
