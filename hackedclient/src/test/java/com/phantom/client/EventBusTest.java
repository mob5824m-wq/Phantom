package com.phantom.client;

import com.phantom.client.event.Cancellable;
import com.phantom.client.event.EventBus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Behavioural tests for Phantom's lightweight event bus. */
class EventBusTest {

    private EventBus bus;

    @BeforeEach
    void setUp() {
        bus = new EventBus();
    }

    @Test
    void subscribeAndUnsubscribe() {
        List<String> calls = new ArrayList<>();
        EventBus.Subscription subscription = bus.subscribe(TestEvent.class, event -> calls.add("first"));

        bus.post(new TestEvent());
        assertEquals(List.of("first"), calls);

        bus.unsubscribe(subscription);
        bus.post(new TestEvent());
        assertEquals(List.of("first"), calls, "unsubscribed handler must not be called again");

        // Raw subscriptions (used by modules) behave the same way.
        bus.subscribeRaw(TestEvent.class, (Consumer<TestEvent>) event -> calls.add("raw"), 0);
        bus.post(new TestEvent());
        assertEquals(List.of("first", "raw"), calls);
    }

    @Test
    void higherPriorityHandlersRunFirst() {
        List<String> calls = new ArrayList<>();
        bus.subscribe(TestEvent.class, event -> calls.add("zero"), 0);
        bus.subscribe(TestEvent.class, event -> calls.add("negative"), -5);
        bus.subscribe(TestEvent.class, event -> calls.add("hundred"), 100);

        bus.post(new TestEvent());
        assertEquals(List.of("hundred", "zero", "negative"), calls);
    }

    @Test
    void cancellationStopsRemainingHandlers() {
        List<String> calls = new ArrayList<>();
        bus.subscribe(TestEvent.class, event -> {
            calls.add("canceller");
            event.setCancelled(true);
        }, 10);
        bus.subscribe(TestEvent.class, event -> calls.add("never"), 0);
        bus.subscribe(TestEvent.class, event -> calls.add("alsoNever"), -10);

        bus.post(new TestEvent());
        assertEquals(List.of("canceller"), calls);
    }

    @Test
    void postingAlsoNotifiesSuperTypeHandlers() {
        List<String> calls = new ArrayList<>();
        bus.subscribe(BaseEvent.class, event -> calls.add("base"));
        bus.subscribe(TestEvent.class, event -> calls.add("exact"));

        bus.post(new TestEvent());
        assertEquals(List.of("exact", "base"), calls);

        // A cancelled event must not leak into the super-type handlers either.
        calls.clear();
        bus.subscribe(TestEvent.class, event -> event.setCancelled(true), 100);
        bus.post(new TestEvent());
        assertTrue(calls.isEmpty());
    }

    static class BaseEvent {
    }

    static final class TestEvent extends BaseEvent implements Cancellable {
        private boolean cancelled;

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

        @Override
        public void setCancelled(boolean cancelled) {
            this.cancelled = cancelled;
        }
    }
}
