package com.railcab.train.irctc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Ports ../Backend/src/services/irctc.ts's {@code runWithConcurrency} —
 * a small worker-pool that runs at most {@code limit} thunks at a time,
 * each worker pulling the next unclaimed index (mirrors a Python
 * ThreadPoolExecutor / Node's manual worker-pool pattern). Backed by
 * virtual threads since every thunk here is IO-bound (an outbound IRCTC
 * HTTP call that already never throws — see IrctcHttpClient/AvailabilityFetcher).
 */
public final class ConcurrencyUtils {

	private ConcurrencyUtils() {
	}

	public static <T> List<T> runWithConcurrency(List<Supplier<T>> thunks, int limit) {
		int n = thunks.size();
		if (n == 0) return List.of();

		List<T> results = new ArrayList<>(Collections.nCopies(n, null));
		AtomicInteger nextIndex = new AtomicInteger(0);
		int workers = Math.max(1, Math.min(limit, n));

		try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			List<Future<?>> futures = new ArrayList<>(workers);
			for (int w = 0; w < workers; w++) {
				futures.add(executor.submit(() -> {
					int i;
					while ((i = nextIndex.getAndIncrement()) < n) {
						try {
							results.set(i, thunks.get(i).get());
						} catch (Exception ignored) {
							// Thunks in this module never throw (they catch internally and
							// return null), but guard anyway so one bad task can't sink the pool.
						}
					}
				}));
			}
			for (Future<?> f : futures) {
				try {
					f.get();
				} catch (Exception ignored) {
				}
			}
		}
		return results;
	}
}
