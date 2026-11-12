package com.company.logicstic.validation;

import com.company.logicstic.ai.config.AiDispatchConfiguration;
import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.config.TenancyProperties;
import com.company.logicstic.integration.lark.event.LarkEventProcessingProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationPropertiesBindException;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.*;

class ConfigurationPropertiesValidationTest {

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties({
            TenancyProperties.class,
            LarkEventProcessingProperties.class,
            AiProperties.class
    })
    static class TestConfig {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class, AiDispatchConfiguration.class);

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
