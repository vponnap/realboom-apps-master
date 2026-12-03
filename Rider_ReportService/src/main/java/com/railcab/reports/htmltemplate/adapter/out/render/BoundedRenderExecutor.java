package com.railcab.reports.htmltemplate.adapter.out.render;

import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import com.railcab.reports.htmltemplate.domain.HtmlTemplateConstants;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimitException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateRenderException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException;
import com.railcab.reports.htmltemplate.domain.RenderExecutor;

/**
 * {@link RenderExecutor} on a fixed pool with a bounded queue: at most {@code maxConcurrent} renders run at once, at
 * most {@code queueCapacity} wait, more are refused as busy. A render that exceeds its time limit is cancelled (its
 * thread is interrupted) and the caller gets a limit error; the row and page limits bound how long any render can run.
 */
public class BoundedRenderExecutor implements RenderExecutor, AutoCloseable {

    private static final String THREAD_PREFIX = "html-template-render-";

    private final ThreadPoolExecutor pool;

    /**
     * @param maxConcurrent renders that may run at the same time
     * @param queueCapacity renders that may wait for a free slot (0 = none)
     */
    public BoundedRenderExecutor(int maxConcurrent, int queueCapacity) {
        BlockingQueue<Runnable> queue = queueCapacity > 0 ? new ArrayBlockingQueue<>(queueCapacity)
                : new SynchronousQueue<>();
        this.pool = new ThreadPoolExecutor(maxConcurrent, maxConcurrent, 0L, TimeUnit.MILLISECONDS, queue,
                daemonThreads(), new ThreadPoolExecutor.AbortPolicy());
    }

    @Override
    public <T> T run(Supplier<T> work, Duration timeout) {
        Future<T> future;
        try {
            future = pool.submit(work::get);
        } catch (RejectedExecutionException ex) {
            throw new HtmlTemplateRenderException(HtmlTemplateConstants.MSG_RENDER_BUSY, ex, true);
        }
        try {
            return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            future.cancel(true);
            throw new HtmlTemplateLimitException(HtmlTemplateLimitException.Limit.RENDER_TIME, timeout.toSeconds(),
                    String.format(HtmlTemplateConstants.MSG_RENDER_TIMEOUT, timeout.toSeconds()));
        } catch (InterruptedException ex) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new HtmlTemplateRenderException(HtmlTemplateConstants.MSG_RENDER_FAILED, ex);
        } catch (ExecutionException ex) {
            throw unwrap(ex.getCause());
        }
    }

    private static RuntimeException unwrap(Throwable cause) {
        if (cause instanceof HtmlTemplateLimitException
                || cause instanceof HtmlTemplateRenderException
                || cause instanceof HtmlTemplateValidationException) {
            return (RuntimeException) cause;
        }
        return new HtmlTemplateRenderException(HtmlTemplateConstants.MSG_RENDER_FAILED, cause);
    }

    /** Stops accepting renders and interrupts running ones (called when the application context closes). */
    @Override
    public void close() {
        pool.shutdownNow();
    }

    private static ThreadFactory daemonThreads() {
        AtomicInteger counter = new AtomicInteger();
        return runnable -> {
            Thread thread = new Thread(runnable, THREAD_PREFIX + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }
}
