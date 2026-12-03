package com.rider.workflowservice.notification;

import com.rider.workflowservice.allocation.TaskAllocator;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEventType;
import org.flowable.common.engine.api.delegate.event.FlowableEngineEntityEvent;
import org.flowable.engine.delegate.event.AbstractFlowableEngineEventListener;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flowable.spring.boot.EngineConfigurationConfigurer;
import org.flowable.task.api.TaskInfo;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;

/** Wires task notifications: a small background pool, the "task created" hook on the engine (allocation, then notification), and scheduling. */
@Configuration
@EnableScheduling
public class NotificationConfig {

    /** Notifications go out on their own threads so a slow NMS never holds up a workflow action. */
    @Bean(name = "notificationExecutor")
    public Executor notificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("wf-notify-");
        executor.initialize();
        return executor;
    }

    /**
     * Tells {@link TaskNotifier} whenever the engine creates a task. The notifier needs the engine's own services,
     * so it is fetched lazily when an event arrives rather than injected while the engine is still being built.
     */
    @Bean
    public EngineConfigurationConfigurer<SpringProcessEngineConfiguration> taskCreatedNotifications(ObjectProvider<TaskNotifier> notifier,
                                                                                                  ObjectProvider<TaskAllocator> allocator,
                                                                                                  ObjectProvider<com.rider.workflowservice.service.DepartmentTaskTokens> departments) {
        return configuration -> configuration.setEventListeners(List.of(new AbstractFlowableEngineEventListener(Set.of(FlowableEngineEventType.TASK_CREATED)) {
            @Override
            protected void taskCreated(FlowableEngineEntityEvent event) {
                if (event.getEntity() instanceof TaskInfo task) {
                    // Department tokens first, so allocation and the notification see the organization's own departments.
                    com.rider.workflowservice.service.DepartmentTaskTokens tokens = departments.getIfAvailable();
                    if (tokens != null) {
                        tokens.qualify(task.getId());
                    }
                    // Allocation first, so the notification goes to the person the step was handed to.
                    TaskAllocator allocation = allocator.getIfAvailable();
                    if (allocation != null) {
                        allocation.allocate(task.getId());
                    }
                    TaskNotifier target = notifier.getIfAvailable();
                    if (target != null) {
                        target.taskCreated(task.getId());
                    }
                }
            }
        }));
    }
}
