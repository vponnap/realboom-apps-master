package com.railcab.searchsync.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.searchsync.application.plan.SourceRegistry;
import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.support.InMemorySource;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The SPI: a source type is discovered from the factories it is given; nothing else changes. */
class SourceRegistryTest {

    @Test
    void aNewSourceTypeIsJustAnotherFactory() {
        InMemorySource custom = new InMemorySource();
        SourceRegistry registry = new SourceRegistry(List.of(custom));
        assertThat(registry.require("memory")).isSameAs(custom);
        assertThat(registry.require("MEMORY")).isSameAs(custom);
        assertThat(registry.types()).containsExactly("memory");
    }

    @Test
    void unknownTypesAndDuplicatesAreErrors() {
        SourceRegistry registry = new SourceRegistry(List.of(new InMemorySource()));
        assertThatThrownBy(() -> registry.require("kafka")).isInstanceOf(InvalidJobException.class).hasMessageContaining("available");
        assertThatThrownBy(() -> new SourceRegistry(List.of(new InMemorySource(), new InMemorySource())))
                .isInstanceOf(IllegalStateException.class);
    }
}
