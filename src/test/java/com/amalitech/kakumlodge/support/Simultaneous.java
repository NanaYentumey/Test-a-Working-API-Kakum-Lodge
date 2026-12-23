package com.amalitech.kakumlodge.support;

import io.restassured.response.Response;
import java.util.List;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** Sends several requests at the same moment, as impatient apps on a slow network do. */
public final class Simultaneous {

    private Simultaneous() {}

    /** Sends this many copies of a request together and returns every response. */
    public static List<Response> send(int copies, Supplier<Response> request) {
        CyclicBarrier allReady = new CyclicBarrier(copies);
        try (ExecutorService executor = Executors.newFixedThreadPool(copies)) {
            List<CompletableFuture<Response>> responses =
                    Stream.generate(() -> sendWhenAllReady(allReady, request, executor))
                            .limit(copies)
                            .toList();
            return responses.stream().map(CompletableFuture::join).toList();
        }
    }

    private static CompletableFuture<Response> sendWhenAllReady(
            CyclicBarrier allReady, Supplier<Response> request, ExecutorService executor) {
        return CompletableFuture.supplyAsync(
                () -> {
                    awaitAll(allReady);
                    return request.get();
                },
                executor);
    }

    private static void awaitAll(CyclicBarrier allReady) {
        try {
            allReady.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted before sending a request", e);
        } catch (BrokenBarrierException e) {
            throw new IllegalStateException("Another copy failed before the requests were sent", e);
        }
    }
}
