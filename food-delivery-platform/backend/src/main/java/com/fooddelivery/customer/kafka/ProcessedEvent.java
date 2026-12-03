package com.fooddelivery.customer.kafka;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("processed_events")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProcessedEvent {
  @Id private String eventId;
  private String consumer;

  @Indexed(expireAfterSeconds = 604800)
  private Instant processedAt;
}
