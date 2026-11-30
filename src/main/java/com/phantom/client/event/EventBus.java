package com.phantom.client.event;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Lightweight, type-safe event bus used by Phantom's modules.
 * NeoForge events are forwarded into this bus by {@code EventBridge}.
 */
public final class EventBus {
    private final Map<Class<?>, List<Handler>> handlers = new HashMap<>();

    /** Registers a listener and returns a handle that can be used to remove it. */
    public synchronized <T> Subscription subscribe(Class<T> type, Consumer<T> listener, int priority) {
        Handler handler = new Handler(type, listener, priority);
        handlers.computeIfAbsent(type, key -> new ArrayList<>()).add(handler);
        handlers.get(type).sort(Comparator.comparingInt((Handler h) -> h.priority).reversed());
        return new Subscription(type, handler);
    }

    public <T> Subscription subscribe(Class<T> type, Consumer<T> listener) {
        return subscribe(type, listener, 0);
    }

    /** Non-generic variant used when subscriptions are stored as raw handles. */
    public synchronized Subscription subscribeRaw(Class<?> type, Consumer<?> listener, int priority) {
        Handler handler = new Handler(type, listener, priority);
        handlers.computeIfAbsent(type, key -> new ArrayList<>()).add(handler);
        handlers.get(type).sort(Comparator.comparingInt((Handler h) -> h.priority).reversed());
        return new Subscription(type, handler);
    }

    public synchronized void unsubscribe(Subscription subscription) {
        if (subscription == null) return;
        List<Handler> list = handlers.get(subscription.type());
        if (list != null) {
            list.remove(subscription.handler());
            if (list.isEmpty()) handlers.remove(subscription.type());
        }
    }

    /** Posts an event to listeners of its exact type and of its super types. */
    @SuppressWarnings("unchecked")
    public void post(Object event) {
        if (event == null) return;
        for (Class<?> type = event.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            List<Handler> snapshot;
            synchronized (this) {
                List<Handler> current = handlers.get(type);
                snapshot = current == null ? List.of() : new ArrayList<>(current);
            }
            for (Handler handler : snapshot) {
                if (event instanceof Cancellable cancellable && cancellable.isCancelled()) return;
                try {
                    ((Consumer<Object>) handler.listener()).accept(event);
                } catch (Exception e) {
                    com.phantom.client.PhantomClient.LOGGER.error("Exception in event handler for {}", type.getSimpleName(), e);
                }
            }
        }
    }

    public synchronized void clear() {
        handlers.clear();
    }

    private static final class Handler {
        private final Class<?> type;
        private final Consumer<?> listener;
        private final int priority;

        private Handler(Class<?> type, Consumer<?> listener, int priority) {
            this.type = type;
            this.listener = listener;
            this.priority = priority;
        }

        private Class<?> type() { return type; }
        private Consumer<?> listener() { return listener; }
        private int priority() { return priority; }
    }

    public record Subscription(Class<?> type, Handler handler) {}
}
