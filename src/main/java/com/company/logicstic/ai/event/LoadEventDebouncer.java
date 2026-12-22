package com.company.logicstic.ai.event;

import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.tenancy.TenantContext;
import com.company.logicstic.tenancy.TenantDataSourceService;
import java.time.Instant;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class LoadEventDebouncer {

    private final AiProperties properties;
    private final ApplicationEventPublisher publisher;
    private final ScheduledExecutorService scheduler;
    /** One pending task per load; an entry is removed as soon as its task is dispatched or flushed. */
    private final ConcurrentMap<UUID, DebounceTask> activeTasks = new ConcurrentHashMap<>();

    private final boolean tenancyEnabled;
    private final ObjectProvider<TenantDataSourceService> tenants;

    public LoadEventDebouncer(AiProperties properties, ApplicationEventPublisher publisher) {
        this(properties, publisher, false, null);
    }

    @Autowired
    public LoadEventDebouncer(
            AiProperties properties,
            ApplicationEventPublisher publisher,
            @Value("${app.tenancy.enabled:false}") boolean tenancyEnabled,
            ObjectProvider<TenantDataSourceService> tenants) {
        this(properties, publisher, defaultScheduler(), tenancyEnabled, tenants);
    }

    LoadEventDebouncer(
            AiProperties properties, ApplicationEventPublisher publisher, ScheduledExecutorService scheduler) {
        this(properties, publisher, scheduler, false, null);
    }

    LoadEventDebouncer(
            AiProperties properties,
            ApplicationEventPublisher publisher,
            ScheduledExecutorService scheduler,
            boolean tenancyEnabled,
            ObjectProvider<TenantDataSourceService> tenants) {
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
        // compute() is atomic per key, so merging the pending fields, cancelling the previous timer and
        // scheduling the next one need no per-load lock object (which would never be released).
        activeTasks.compute(loadId, (id, existingTask) -> {
            Set<String> mergedFields = new HashSet<>(fields != null ? fields : Set.of());
            if (existingTask != null) {
                existingTask.future().cancel(false);
                mergedFields.addAll(existingTask.fields());
            }
            mergedFields.removeIf(Objects::isNull);
            Object token = new Object();
            ScheduledFuture<?> future =
                    scheduler.schedule(() -> fire(id, token), properties.debounceSeconds(), TimeUnit.SECONDS);
            return new DebounceTask(token, tenantId, source, Set.copyOf(mergedFields), future);
        });
    }

    public void flush(UUID loadId) {
        if (loadId == null) return;
        DebounceTask task = activeTasks.remove(loadId);
        if (task != null) {
            task.future().cancel(false);
            dispatch(loadId, task);
        }
    }

    /**
     * Timer callback. It dispatches only while its own task is still the pending one: a timer that
     * already started when a newer event replaced (and absorbed) its task, or when flush() claimed it,
     * must neither publish a second time nor remove the newer task.
     */
    private void fire(UUID loadId, Object token) {
        DebounceTask task = activeTasks.get(loadId);
        if (task != null && task.token() == token && activeTasks.remove(loadId, task)) {
            dispatch(loadId, task);
        }
    }

    private void dispatch(UUID loadId, DebounceTask task) {
        try {
            LoadChangedInternalEvent event =
                    new LoadChangedInternalEvent(loadId, task.tenantId(), task.source(), task.fields(), Instant.now());
            log.info(
                    "Dispatching debounced LoadChangedInternalEvent loadId={} tenantId={} source={} fieldsCount={}",
                    loadId,
                    task.tenantId(),
                    task.source(),
                    task.fields().size());
            publishInTenant(task.tenantId(), event);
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

    private record DebounceTask(
            Object token, String tenantId, String source, Set<String> fields, ScheduledFuture<?> future) {}
}
