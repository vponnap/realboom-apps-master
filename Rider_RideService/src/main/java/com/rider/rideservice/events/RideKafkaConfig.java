package com.rider.rideservice.events;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class RideKafkaConfig {
    @Bean
    KafkaAdmin.NewTopics rideTopics(@Value("${rider.kafka.partitions:3}") int partitions,
            @Value("${rider.kafka.replication-factor:1}") short replicas) {
        return new KafkaAdmin.NewTopics(
                new NewTopic(RideEventConstants.TOPIC_RIDE_CREATED, partitions, replicas),
                new NewTopic(RideEventConstants.TOPIC_RIDE_LIFECYCLE, partitions, replicas),
                new NewTopic("ride-payment-results", partitions, replicas),
                new NewTopic("ride-payment-results.DLT", partitions, replicas),
                // nms-voice-responses itself is created by its producer (Rider_NMS); its dead letters are ours.
                new NewTopic(VoiceResponseConstants.DLT_TOPIC, partitions, replicas));
    }
    @Bean
    DefaultErrorHandler paymentEventErrorHandler(KafkaTemplate<String, String> kafka) {
        var recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, exception) -> new TopicPartition(record.topic() + ".DLT", record.partition()));
        recoverer.setFailIfSendResultIsError(true);
        return new DefaultErrorHandler(recoverer, new FixedBackOff(2000, 4));
    }
}
