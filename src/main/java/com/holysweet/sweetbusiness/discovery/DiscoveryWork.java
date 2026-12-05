package com.holysweet.sweetbusiness.discovery;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

/** Supplies a scheduling boundary without giving discoverers ownership of threads or logging. */
public interface DiscoveryWork {

    static String describeFailure(Throwable exception) {
        while (exception instanceof java.util.concurrent.CompletionException && exception.getCause() != null) {
            exception = exception.getCause();
        }
        if (exception instanceof java.util.concurrent.CancellationException cancelled) throw cancelled;
        if (exception instanceof Error error && !(error instanceof LinkageError)) throw error;
        return exception.getClass().getName() + ": " + exception.getMessage();
    }

    <T> CompletableFuture<T> submit(String unit, String detail, Supplier<T> operation);

    default <T> CompletableFuture<T> submit(String detail, Supplier<T> operation) {
        return submit("operation", detail, operation);
    }

    default <T> CompletableFuture<Void> forEach(Iterable<T> values,
                                               Function<T, CompletableFuture<?>> operation) {
        var iterator = values.iterator();
        class Cursor {
            private CompletableFuture<Void> advance() {
                // Bound continuation allocation as well as work, including long runs of filtered entries.
                return submit("sequence", "advance discovery cursor", () -> null).thenCompose(ignored -> {
                    CompletableFuture<Void> batch = CompletableFuture.completedFuture(null);
                    for (int i = 0; i < 64 && iterator.hasNext(); i++) {
                        T value = iterator.next();
                        batch = batch.thenCompose(unused -> operation.apply(value).thenApply(result -> null));
                    }
                    return batch.thenCompose(unused -> iterator.hasNext()
                            ? advance() : CompletableFuture.completedFuture(null));
                });
            }
        }
        return new Cursor().advance();
    }
}
