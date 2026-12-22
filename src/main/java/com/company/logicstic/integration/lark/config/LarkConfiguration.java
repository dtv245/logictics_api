package com.company.logicstic.integration.lark.config;

import com.company.logicstic.integration.lark.auth.InMemoryOAuthStateStore;
import com.company.logicstic.integration.lark.auth.JdbcOAuthStateStore;
import com.company.logicstic.integration.lark.auth.OAuthStateStore;
import com.company.logicstic.integration.lark.base.LarkBaseProperties;
import com.company.logicstic.tenancy.TenantRoutingDataSource;
import java.time.Duration;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestTemplate;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({LarkProperties.class, LarkBaseProperties.class})
public class LarkConfiguration {

    @Bean
    @ConditionalOnMissingBean(OAuthStateStore.class)
    public OAuthStateStore oauthStateStore(
            @Qualifier("dataSource") ObjectProvider<DataSource> primaryDataSource,
            @Qualifier("controlDataSource") ObjectProvider<DataSource> controlDataSource) {
        // The control database is shared by all instances in a multi-tenant
        // deployment; a single-tenant deployment uses its primary database.
        DataSource shared = controlDataSource.getIfAvailable();
        if (shared == null) {
            shared = primaryDataSource.getIfAvailable();
        }
        // A routing DataSource needs an authenticated tenant, but OAuth state is
        // consumed before authentication. This combination only occurs in
        // single-tenant test harnesses, where an in-memory store is correct.
        if (shared instanceof TenantRoutingDataSource) {
            shared = null;
        }
        return shared == null ? new InMemoryOAuthStateStore() : new JdbcOAuthStateStore(new JdbcTemplate(shared));
    }

    @Bean
    @ConditionalOnMissingBean(RestTemplate.class)
    public RestTemplate restTemplate(
            @Value("${app.lark.http.connect-timeout:5s}") Duration connectTimeout,
            @Value("${app.lark.http.read-timeout:15s}") Duration readTimeout) {
        if (connectTimeout.isNegative()
                || connectTimeout.isZero()
                || readTimeout.isNegative()
                || readTimeout.isZero()) {
            throw new IllegalStateException("Lark HTTP timeouts must be positive");
        }
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return new RestTemplate(factory);
    }
}
