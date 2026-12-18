package com.company.logicstic.ai.event;

import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.config.TenantContext;
import com.company.logicstic.service.TenantDataSourceService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

@Component
@Slf4j
public class LoadEventDebouncer {

    private final AiProperties properties;
    private final ApplicationEventPublisher publisher;
    private final ScheduledExecutorService scheduler;
    private final ConcurrentMap<UUID, DebounceTask> activeTasks = new ConcurrentHashMap<>();
    private final ConcurrentMap<UUID, Object> loadLocks = new ConcurrentHashMap<>();
    private final boolean tenancyEnabled;
    private final ObjectProvider<TenantDataSourceService> tenants;

    public LoadEventDebouncer(AiProperties properties, ApplicationEventPublisher publisher) {
        this(properties, publisher, false, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public LoadEventDebouncer(AiProperties properties, ApplicationEventPublisher publisher,
                              @Value("${app.tenancy.enabled:false}") boolean tenancyEnabled,
                              ObjectProvider<TenantDataSourceService> tenants) {
        this(properties, publisher, defaultScheduler(), tenancyEnabled, tenants);
    }

    LoadEventDebouncer(AiProperties properties, ApplicationEventPublisher publisher, ScheduledExecutorService scheduler) {
        this(properties, publisher, scheduler, false, null);
    }

    LoadEventDebouncer(AiProperties properties, ApplicationEventPublisher publisher, ScheduledExecutorService scheduler,
                       boolean tenancyEnabled, ObjectProvider<TenantDataSourceService> tenants) {
        this.properties = properties;
        this.publisher = publisher;
        this.scheduler = scheduler;
        this.tenancyEnabled = tenancyEnabled;
        this.tenants = tenants;
    }

    private static ScheduledExecutorService defaultScheduler() {
        return Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "load-event-debouncer");
            t.setDaemon(true);
            return t;
        });
    }

    public void onEvent(UUID loadId, String tenantId, String source, Set<String> fields) {
        if (loadId == null) return;
        Object lock = loadLocks.computeIfAbsent(loadId, k -> new Object());
        synchronized (lock) {
            activeTasks.compute(loadId, (id, existingTask) -> {
                Set<String> mergedFields = new HashSet<>(fields != null ? fields : Set.of());
                if (existingTask != null) {
                    existingTask.future().cancel(false);
                    mergedFields.addAll(existingTask.fields());
                }
                long delay = properties.debounceSeconds();
                ScheduledFuture<?> future = scheduler.schedule(
                    () -> dispatch(id, tenantId, source, mergedFields),
                    delay,
                    TimeUnit.SECONDS
                );
                return new DebounceTask(tenantId, source, mergedFields, future);
            });
        }
    }

    public void flush(UUID loadId) {
        if (loadId == null) return;
        Object lock = loadLocks.computeIfAbsent(loadId, k -> new Object());
        DebounceTask task;
        synchronized (lock) {
            task = activeTasks.remove(loadId);
        }
        if (task != null) {
            task.future().cancel(false);
            dispatch(loadId, task.tenantId(), task.source(), task.fields());
        }
    }

    private void dispatch(UUID loadId, String tenantId, String source, Set<String> fields) {
        try {
            activeTasks.remove(loadId);
            LoadChangedInternalEvent event = new LoadChangedInternalEvent(
                loadId, tenantId, source, fields, Instant.now()
            );
            log.info("Dispatching debounced LoadChangedInternalEvent loadId={} tenantId={} source={} fieldsCount={}",
                loadId, tenantId, source, fields.size());
            publishInTenant(tenantId, event);
        } catch (Exception e) {
            log.error("Failed to dispatch LoadChangedInternalEvent for loadId={}", loadId, e);
        }
    }

    /**
     * The scheduler thread carries no request context, so bind the event's tenant
     * (and its datasource when tenancy is on) for the synchronous @Transactional
     * listeners, then restore whatever the calling thread had (flush() may run on
     * a request thread).
     */
    private void publishInTenant(String tenantId, LoadChangedInternalEvent event) {
        if (tenantId == null || tenantId.isBlank()) {
            publisher.publishEvent(event);
            return;
        }
        Optional<String> previous = TenantContext.getTenantId();
        if (previous.filter(bound -> !bound.equals(tenantId)).isPresent()) {
            throw new IllegalStateException("Debounced load event tenant does not match the bound tenant");
        }
        try {
            TenantContext.setTenantId(tenantId);
            if (tenancyEnabled) {
                TenantDataSourceService service = tenants == null ? null : tenants.getIfAvailable();
                if (service == null) {
                    throw new IllegalStateException("Tenant datasource service is unavailable");
                }
                service.ensureTenantDataSource(tenantId);
            }
            publisher.publishEvent(event);
        } finally {
            if (previous.isPresent()) TenantContext.setTenantId(previous.get());
            else TenantContext.clear();
        }
    }

    private record DebounceTask(String tenantId, String source, Set<String> fields, ScheduledFuture<?> future) {}
}
