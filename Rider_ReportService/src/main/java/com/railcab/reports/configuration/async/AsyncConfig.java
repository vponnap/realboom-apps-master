package com.railcab.reports.configuration.async;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import com.railcab.reports.constants.ReportsConstants;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

@Configuration
@EnableAsync
@Slf4j
public class AsyncConfig {

	@Value("${report.scheduler.queue-capacity:1000}")
	private int reportSchedulerQueueCapacity;

	@Value("${report.scheduler.pool-size:2}")
	private int reportSchedulerPoolSize;

	@Value("${report.merchant.pool-size:1}")
	private int merchantReportPoolSize;

	@Value("${report.merchant.queue-capacity:1000}")
	private int merchantReportQueueCapacity;

	/**
	 * Virtual thread executor for payment processing (Java 21+).
	 *
	 * Benefits over ThreadPoolTaskExecutor: - No fixed pool size limits (scales to
	 * millions of concurrent tasks) - Lower memory footprint (~KB vs ~MB per
	 * thread) - No queue capacity concerns or rejection policies needed - Ideal for
	 * I/O-bound operations like payment processing
	 *
	 * Virtual threads automatically yield during blocking I/O operations, allowing
	 * the underlying platform thread to handle other virtual threads.
	 */

	/**
	 * Creates and configures the thread pool executor used for asynchronous report
	 * dispatching within the application.
	 * <p>
	 * This executor is optimized for high-throughput, burst-heavy workloads such as
	 * generating and delivering reports. It defines a fixed core pool, allows
	 * scaling to additional threads during peak load, and provides a large queue to
	 * buffer incoming tasks. Core threads are allowed to time out to reduce idle
	 * resource usage.
	 * </p>
	 *
	 * <b>Configuration Details:</b>
	 * <ul>
	 * <li><b>Thread Name Prefix:</b> "reports-dispatch-" for easier log
	 * tracing.</li>
	 * <li><b>Core Pool Size (16):</b> Minimum number of threads always kept
	 * alive.</li>
	 * <li><b>Max Pool Size (32):</b> Upper limit for thread expansion under heavy
	 * load.</li>
	 * <li><b>Queue Capacity (1000):</b> Allows buffering of a large number of tasks
	 * when threads are busy.</li>
	 * <li><b>Allow Core Thread Timeout:</b> Enables idle core threads to shut down
	 * to save resources.</li>
	 * </ul>
	 *
	 * @return a fully configured {@link Executor} backed by
	 *         {@link ThreadPoolTaskExecutor}
	 */
	/**
	 * Scheduler / orchestration executor
	 */
	/**
	 * Executor dedicated to REPORT SCHEDULING / ORCHESTRATION.
	 *
	 * Responsibilities: - Trigger scheduled report jobs (cron / fixed-delay) -
	 * Enqueue jobs to report-generation executors - Perform lightweight
	 * coordination only
	 *
	 * MUST NOT: - Run report generation logic - Block for long durations
	 */
	@Bean(name = "reportSchedulerExecutor")
	public Executor schedulerExecutor() {

		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

		// Easy identification in logs and thread dumps
		executor.setThreadNamePrefix("reports-scheduler-");

		executor.setCorePoolSize(reportSchedulerPoolSize);
		executor.setMaxPoolSize(reportSchedulerPoolSize);

		executor.setQueueCapacity(reportSchedulerQueueCapacity);

		/**
		 * IMPORTANT: Scheduler threads must NEVER execute tasks inline.
		 *
		 * AbortPolicy fails fast if scheduling is overloaded, preventing scheduler
		 * starvation or deadlock.
		 */
		executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());

		/**
		 * Allow graceful shutdown: - Let in-flight scheduling tasks complete - Do not
		 * abruptly stop coordination logic
		 */
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(60);

		/**
		 * Core scheduler thread should NOT time out. Scheduling infrastructure must
		 * remain stable.
		 */
		executor.setAllowCoreThreadTimeOut(false);

		executor.initialize();
		return executor;
	}

	/**
	 * Executor dedicated to MongoDB-backed REPORT GENERATION.
	 *
	 * Reports are: - Long-running (minutes) - IO + CPU intensive - Heavy on MongoDB
	 * cursors and JVM heap
	 *
	 * Design goals: - Strictly limit parallel execution - Apply backpressure
	 * explicitly - Never block HTTP or scheduler threads
	 */
	@Bean("mongoExecutor")
	public Executor mongoExecutor() {

		ThreadPoolTaskExecutor exec = new ThreadPoolTaskExecutor();

		// Helps identify report threads in logs and thread dumps
		exec.setThreadNamePrefix("mongo-report-");

		/**
		 * HARD LIMIT on parallel report execution.
		 *
		 * Only 3 report jobs can run at the same time per pod. This protects: - MongoDB
		 * from cursor overload - JVM heap from memory spikes - GC from thrashing
		 */
		exec.setCorePoolSize(3);
		exec.setMaxPoolSize(3);

		/**
		 * Small, bounded queue.
		 *
		 * Prevents excessive in-memory backlog when many users trigger report
		 * generation simultaneously.
		 */
		exec.setQueueCapacity(50);

		/**
		 * IMPORTANT: We must NEVER allow the caller thread (HTTP / scheduler) to
		 * execute report jobs.
		 *
		 * AbortPolicy fails fast with RejectedExecutionException, enabling clean
		 * backpressure (HTTP 439 / BUSY response).
		 */
		exec.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());

		/**
		 * Allow graceful shutdown: - Running reports are allowed to finish - No new
		 * reports are accepted
		 */
		exec.setWaitForTasksToCompleteOnShutdown(true);
		exec.setAwaitTerminationSeconds(300); // reports may take long

		/**
		 * Core threads should NOT time out. Creating threads for long-running jobs
		 * repeatedly adds unnecessary overhead.
		 */
		exec.setAllowCoreThreadTimeOut(false);

		exec.initialize();
		return exec;
	}

	/**
	 * CPU-heavy report generation (CSV / XLSX / PDF)
	 */
	/**
	 * Executor dedicated to REPORT GENERATION.
	 *
	 * Reports are: - Long-running (minutes) - CPU + IO intensive - Heavy on MongoDB
	 * and JVM heap
	 *
	 * Therefore: - Parallelism MUST be strictly limited - Queue MUST be bounded -
	 * Backpressure MUST be explicit (fail fast)
	 */
	@Bean(name = "reportsGenerationExecutor")
	public Executor reportsGenerationExecutor() {

		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

		// Helps identify report threads in logs and thread dumps
		executor.setThreadNamePrefix("reports-gen-");

		/**
		 * HARD LIMIT on parallel report execution.
		 *
		 * Only 3 reports are allowed to run at the same time per pod. This prevents: -
		 * MongoDB overload - JVM heap pressure - GC thrashing
		 */
		executor.setCorePoolSize(3);
		executor.setMaxPoolSize(3);

		/**
		 * Small bounded queue.
		 *
		 * Prevents thousands of reports from sitting in memory when many users click
		 * "Generate" simultaneously.
		 */
		executor.setQueueCapacity(50);

		/**
		 * IMPORTANT: We must NEVER allow caller threads (HTTP / scheduler) to execute
		 * report jobs.
		 *
		 * AbortPolicy fails fast with RejectedExecutionException, allowing us to return
		 * HTTP 439 (Too Many Requests).
		 */
		executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());

		/**
		 * Reports may run for a long time. During shutdown: - Let running reports
		 * finish gracefully - Do not abruptly interrupt file generation
		 */
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(300); // allow long jobs to complete

		/**
		 * Core threads should NOT time out. Creating report threads repeatedly is
		 * expensive and unnecessary.
		 */
		executor.setAllowCoreThreadTimeOut(false);

		executor.initialize();
		return executor;
	}

	/**
	 * Merchant report orchestration.
	 *
	 * A merchant job coordinates validation, data fetch, file generation, and
	 * delivery. The actual generation and delivery work is delegated to their
	 * dedicated executors, so this pool must stay separate to avoid executor
	 * starvation when many merchant jobs are submitted at once. When the queue is
	 * full, submitters block instead of dropping merchant jobs.
	 */
	@Bean(name = ReportsConstants.BEAN_MERCHANT_REPORT_EXECUTOR)
	public Executor merchantReportExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setThreadNamePrefix("merchant-report-");
		executor.setCorePoolSize(merchantReportPoolSize);
		executor.setMaxPoolSize(merchantReportPoolSize);
		executor.setQueueCapacity(merchantReportQueueCapacity);
		executor.setRejectedExecutionHandler((task, threadPoolExecutor) -> {
			try {
				threadPoolExecutor.getQueue().put(task);
			} catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				throw new java.util.concurrent.RejectedExecutionException("Interrupted while waiting to queue merchant report", ex);
			}
		});
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(300);
		executor.setAllowCoreThreadTimeOut(false);
		executor.initialize();
		return executor;
	}


	/**
	 * IO-bound delivery (S3 / SMTP / SFTP)
	 */
	/**
	 * Executor for long-running report generation jobs.
	 *
	 * Design principles: - Report jobs are CPU + IO heavy and run for minutes -
	 * Parallel execution MUST be limited to protect MongoDB and JVM heap -
	 * Backpressure must be explicit (fail fast), not implicit (block caller)
	 */
	@Bean("reportsDispatchExecutor")
	public Executor reportsExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		// Prefix for easy identification in thread dumps & logs
		executor.setThreadNamePrefix("reports-dispatch-");
		/**
		 * Core and max pool size are kept SAME to enforce a HARD LIMIT on parallel
		 * report execution.
		 *
		 * Only 3 report jobs will ever run in parallel per pod.
		 */
		executor.setCorePoolSize(3);
		executor.setMaxPoolSize(3);
		/**
		 * Small bounded queue.
		 *
		 * Prevents unbounded memory usage when many users click "Generate Report" at
		 * the same time.
		 */
		executor.setQueueCapacity(50);
		/**
		 * We do NOT want caller threads (HTTP / scheduler) to execute report jobs.
		 *
		 * AbortPolicy fails fast with RejectedExecutionException so we can return HTTP
		 * 439 (Too Many Requests).
		 */
		executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
		/**
		 * Allow graceful shutdown: - Ongoing reports are allowed to finish - No new
		 * reports are accepted
		 */
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(300); // allow long-running reports to finish
		/**
		 * Core threads should NOT time out. Report execution is sporadic but expensive
		 * to create threads repeatedly.
		 */
		executor.setAllowCoreThreadTimeOut(false);
		executor.initialize();
		return executor;
	}

	@PreDestroy
	public void shutdown() {
		log.info(ReportsConstants.LOG_REPORTHUB_SHUTDOWN);
	}
}
