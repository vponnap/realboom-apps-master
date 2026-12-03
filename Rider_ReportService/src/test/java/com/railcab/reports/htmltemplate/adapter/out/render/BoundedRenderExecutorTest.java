package com.railcab.reports.htmltemplate.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimitException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateRenderException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException;

/** Deterministic: blocking work waits on latches that the test releases; nothing sleeps. */
class BoundedRenderExecutorTest {

    private static final Duration LONG = Duration.ofSeconds(30);

    @Test
    void returnsTheResultOfTheWork() {
        try (BoundedRenderExecutor executor = new BoundedRenderExecutor(1, 1)) {
            assertThat(executor.run(() -> "pdf", LONG)).isEqualTo("pdf");
        }
    }

    @Test
    void stopsWaitingAfterTheTimeLimit() throws InterruptedException {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        try (BoundedRenderExecutor executor = new BoundedRenderExecutor(1, 0)) {
            assertThatThrownBy(() -> executor.run(() -> {
                try {
                    release.await();
                } catch (InterruptedException ex) {
                    interrupted.countDown();
                    Thread.currentThread().interrupt();
                }
                return "late";
            }, Duration.ofMillis(50)))
                    .isInstanceOf(HtmlTemplateLimitException.class)
                    .satisfies(ex -> assertThat(((HtmlTemplateLimitException) ex).getLimit())
                            .isEqualTo(HtmlTemplateLimitException.Limit.RENDER_TIME));
            assertThat(interrupted.await(10, TimeUnit.SECONDS)).as("the timed-out render is cancelled").isTrue();
        } finally {
            release.countDown();
        }
    }

    @Test
    void refusesWorkAsBusyWhenEverySlotAndQueuePlaceIsTaken() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (BoundedRenderExecutor executor = new BoundedRenderExecutor(1, 0)) {
            CompletableFuture<String> first = CompletableFuture.supplyAsync(() -> executor.run(() -> {
                started.countDown();
                try {
                    release.await();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                return "first";
            }, LONG));
            assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() -> executor.run(() -> "second", LONG))
                    .isInstanceOf(HtmlTemplateRenderException.class)
                    .satisfies(ex -> assertThat(((HtmlTemplateRenderException) ex).isBusy()).isTrue());

            release.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo("first");
        } finally {
            release.countDown();
        }
    }

    @Test
    void rethrowsDomainErrorsAndWrapsUnexpectedOnes() {
        try (BoundedRenderExecutor executor = new BoundedRenderExecutor(2, 2)) {
            HtmlTemplateValidationException invalid = HtmlTemplateValidationException.of("htmlBody", "bad");
            assertThatThrownBy(() -> executor.run(() -> {
                throw invalid;
            }, LONG)).isSameAs(invalid);
            HtmlTemplateLimitException limit = new HtmlTemplateLimitException(HtmlTemplateLimitException.Limit.PAGES, 1, "x");
            assertThatThrownBy(() -> executor.run(() -> {
                throw limit;
            }, LONG)).isSameAs(limit);
            assertThatThrownBy(() -> executor.run(() -> {
                throw new IllegalStateException("engine bug");
            }, LONG)).isInstanceOf(HtmlTemplateRenderException.class)
                    .hasMessageNotContaining("engine bug")
                    .hasRootCauseInstanceOf(IllegalStateException.class);
        }
    }
}
