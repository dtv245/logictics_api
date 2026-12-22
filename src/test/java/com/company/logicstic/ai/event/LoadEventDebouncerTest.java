package com.company.logicstic.ai.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.ai.config.AiProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

/** PERF-03: no state outlives a dispatched load, and a superseded timer never publishes. */
class LoadEventDebouncerTest {

    private final List<Runnable> timers = new ArrayList<>();
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final LoadEventDebouncer debouncer = new LoadEventDebouncer(
            new AiProperties(true, true, false, 30, 5, 3, "None", "", "", "", 4096, 15),
            publisher,
            capturingScheduler(),
            false,
            null);

    @Test
    void nothingIsRetainedAfterDispatchOrFlush() {
        for (int i = 0; i < 50; i++) {
            debouncer.onEvent(UUID.randomUUID(), "acme", "TMS", Set.of("status"));
        }
        assertEquals(50, pendingLoads());

        timers.forEach(Runnable::run);

        assertEquals(0, pendingLoads());
        verify(publisher, times(50)).publishEvent(any(LoadChangedInternalEvent.class));
    }

    @Test
    void aTimerAlreadyRunningWhenItsTaskWasReplacedDoesNotPublishOrDropTheNewTask() {
        UUID loadId = UUID.randomUUID();
        debouncer.onEvent(loadId, "acme", "TMS", Set.of("status"));
        debouncer.onEvent(loadId, "acme", "LARK_BASE", Set.of("dates"));

        timers.get(0).run(); // the first timer was cancelled too late and runs anyway
        verify(publisher, never()).publishEvent(any());
        assertEquals(1, pendingLoads());

        timers.get(1).run();
        ArgumentCaptor<LoadChangedInternalEvent> event = ArgumentCaptor.forClass(LoadChangedInternalEvent.class);
        verify(publisher).publishEvent(event.capture());
        assertEquals(Set.of("status", "dates"), event.getValue().changedFields());
        assertEquals(0, pendingLoads());
    }

    @Test
    void aTimerFiringAfterFlushDoesNotPublishTwice() {
        UUID loadId = UUID.randomUUID();
        debouncer.onEvent(loadId, "acme", "TMS", Set.of("status"));

        debouncer.flush(loadId);
        timers.get(0).run();

        verify(publisher, times(1)).publishEvent(any(LoadChangedInternalEvent.class));
        assertEquals(0, pendingLoads());
    }

    private int pendingLoads() {
        return ((Map<?, ?>) ReflectionTestUtils.getField(debouncer, "activeTasks")).size();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private ScheduledExecutorService capturingScheduler() {
        ScheduledExecutorService scheduler = mock(ScheduledExecutorService.class);
        when(scheduler.schedule(any(Runnable.class), anyLong(), eq(TimeUnit.SECONDS)))
                .thenAnswer(call -> {
                    timers.add(call.getArgument(0));
                    return mock(ScheduledFuture.class);
                });
        return scheduler;
    }
}
