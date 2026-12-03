package com.railcab.config.qa.adapter.out.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** The high-water mark of the studio case numbers (table {@code config_qa_studio_counter}); it only goes up. */
@Entity
@Table(name = "config_qa_studio_counter")
@Getter
@Setter
public class QaStudioCounterEntity {

    @Id
    @Column(name = "id", length = 16, nullable = false)
    private String id;

    @Column(name = "last_number", nullable = false)
    private int lastNumber;
}
