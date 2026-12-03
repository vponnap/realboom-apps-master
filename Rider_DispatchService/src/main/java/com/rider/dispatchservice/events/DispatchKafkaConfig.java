package com.rider.dispatchservice.events;

import com.rider.dispatchservice.dispatch.service.DispatchConstants;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class DispatchKafkaConfig {
    @Bean
    NewTopic rideCreatedTopic(@Value("${rider.kafka.partitions:3}") int partitions,
            @Value("${rider.kafka.replication-factor:1}") short replicas) {
        return new NewTopic(EventConstants.RIDE_CREATED_TOPIC, partitions, replicas);
    }
    @Bean
    NewTopic rideCreatedDlt(@Value("${rider.kafka.partitions:3}") int partitions,
            @Value("${rider.kafka.replication-factor:1}") short replicas) {
        return new NewTopic(EventConstants.RIDE_CREATED_DLT, partitions, replicas);
    }
    @Bean
    NewTopic rideLifecycleTopic(@Value("${rider.kafka.partitions:3}") int partitions,
            @Value("${rider.kafka.replication-factor:1}") short replicas) {
        return new NewTopic(DispatchConstants.RIDE_LIFECYCLE_TOPIC, partitions, replicas);
    }
    @Bean
    NewTopic rideLifecycleDlt(@Value("${rider.kafka.partitions:3}") int partitions,
            @Value("${rider.kafka.replication-factor:1}") short replicas) {
        return new NewTopic(DispatchConstants.RIDE_LIFECYCLE_TOPIC + EventConstants.DLT_SUFFIX, partitions, replicas);
    }
    @Bean
    DefaultErrorHandler dispatchErrorHandler(KafkaTemplate<String, String> kafka) {
        var recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, exception) -> new TopicPartition(record.topic() + EventConstants.DLT_SUFFIX, record.partition()));
        recoverer.setFailIfSendResultIsError(true);
        return new DefaultErrorHandler(recoverer, new FixedBackOff(2000, 4));
    }
}
