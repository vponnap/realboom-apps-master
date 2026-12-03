package com.railcab.config.qa.adapter.out.mongo;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.Setter;

/** The high-water mark of the studio case numbers (collection {@code config_qa_studio_counter}); it only goes up. */
@Document(collection = "config_qa_studio_counter")
@Getter
@Setter
public class QaStudioCounterDocument {

    @Id
    private String id;
    private int lastNumber;
}
