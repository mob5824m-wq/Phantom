package phantom.launcher;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/** Runs independent download tasks with bounded concurrency and aggregate progress. */
final class DownloadCoordinator {
    private static final int MAX_THREADS = 8;

    private DownloadCoordinator() {
    }

    record Task(String url, Path destination, String sha1, Long size, String label) {
        Task {
            if (destination == null) {
                throw new IllegalArgumentException("Download destination is required");
            }
            destination = destination.toAbsolutePath().normalize();
        }
    }

    interface Listener {
        void progress(int completed, int total, String label);
    }

    static void run(List<Task> tasks, Listener listener, BooleanSupplier cancelled) throws IOException {
        if (tasks == null || tasks.isEmpty()) {
            return;
        }
        if (cancelled != null && cancelled.getAsBoolean()) {
            throw new IOException("Launch preparation cancelled");
        }
        int threads = Math.min(MAX_THREADS, Math.max(1, tasks.size()));
        ExecutorService pool = Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, "phantom-download");
            thread.setDaemon(true);
            return thread;
        });
        CompletionService<Task> completed = new ExecutorCompletionService<>(pool);
        List<Future<Task>> futures = new ArrayList<>();
        try {
            for (Task task : tasks) {
                if (cancelled != null && cancelled.getAsBoolean()) {
                    throw new IOException("Launch preparation cancelled");
                }
                futures.add(completed.submit(() -> {
                    if (cancelled != null && cancelled.getAsBoolean()) {
                        throw new IOException("Launch preparation cancelled");
                    }
                    Net.download(task.url(), task.destination(), task.sha1(), null, cancelled);
                    return task;
                }));
            }
            AtomicInteger count = new AtomicInteger();
            AtomicReference<IOException> failure = new AtomicReference<>();
            for (int index = 0; index < futures.size(); index++) {
                Future<Task> future;
                try {
                    future = completed.take();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Download interrupted", e);
                }
                Task task = null;
                try {
                    task = future.get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Download interrupted", e);
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    IOException io = cause instanceof IOException ioe
                            ? ioe : new IOException("Download failed", cause);
                    failure.compareAndSet(null, io);
                    for (Future<Task> pending : futures) {
                        pending.cancel(true);
                    }
                }
                int done = count.incrementAndGet();
                if (listener != null) {
                    listener.progress(done, futures.size(), task == null ? null : task.label());
                }
                if (failure.get() != null) {
                    break;
                }
            }
            IOException io = failure.get();
            if (io != null) {
                throw io;
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
