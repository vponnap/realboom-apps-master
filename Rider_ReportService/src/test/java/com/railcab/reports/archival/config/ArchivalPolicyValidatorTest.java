package com.railcab.reports.archival.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.reports.archival.config.ArchivalProperties.CollectionPolicy;

class ArchivalPolicyValidatorTest {

    private static ArchivalProperties valid() {
        ArchivalProperties props = new ArchivalProperties();
        props.setEnabled(true);
        props.setHotRetentionDays(30);
        props.setWarmRetentionDays(90);
        props.setBatchSize(100);
        return props;
    }

    private static CollectionPolicy policy(String name, String dateField, Integer hot, Integer warm) {
        CollectionPolicy policy = new CollectionPolicy();
        policy.setName(name);
        policy.setDateField(dateField);
        policy.setHotRetentionDays(hot);
        policy.setWarmRetentionDays(warm);
        return policy;
    }

    private static void validate(ArchivalProperties props) {
        new ArchivalPolicyValidator(props).validate();
    }

    @Test
    void disabledOrWellFormedPoliciesPass() {
        ArchivalProperties disabled = new ArchivalProperties();
        assertThatCode(() -> validate(disabled)).doesNotThrowAnyException();

        ArchivalProperties props = valid();
        List<CollectionPolicy> policies = new ArrayList<>();
        policies.add(null);
        policies.add(policy("a", "createdAt", null, null));
        policies.add(policy("b", "createdAt", 10, 20));
        props.setCollections(policies);
        assertThatCode(() -> validate(props)).doesNotThrowAnyException();
    }

    @Test
    void globalSettingsMustBePositiveAndOrdered() {
        ArchivalProperties zeroHot = valid();
        zeroHot.setHotRetentionDays(0);
        assertThatThrownBy(() -> validate(zeroHot)).isInstanceOf(IllegalStateException.class).hasMessageContaining("> 0");

        ArchivalProperties zeroWarm = valid();
        zeroWarm.setWarmRetentionDays(0);
        assertThatThrownBy(() -> validate(zeroWarm)).isInstanceOf(IllegalStateException.class);

        ArchivalProperties inverted = valid();
        inverted.setWarmRetentionDays(30);
        assertThatThrownBy(() -> validate(inverted)).hasMessageContaining("greater than");

        ArchivalProperties noBatch = valid();
        noBatch.setBatchSize(0);
        assertThatThrownBy(() -> validate(noBatch)).hasMessageContaining("batch-size");
    }

    @Test
    void collectionPoliciesAreCheckedIndividually() {
        assertPolicyRejected(policy(" ", "d", null, null), "name is required");
        assertPolicyRejected(policy("a", " ", null, null), "date-field");
        assertPolicyRejected(policy("a", "d", -1, 50), "retention days must be > 0");
        assertPolicyRejected(policy("a", "d", 10, 0), "retention days must be > 0");
        assertPolicyRejected(policy("a", "d", 50, 40), "warm retention must be greater");
        assertPolicyRejected(policy("a", "d", null, 20), "warm retention must be greater");

        ArchivalProperties duplicate = valid();
        duplicate.setCollections(List.of(policy("a", "d", null, null), policy("a", "d", null, null)));
        assertThatThrownBy(() -> validate(duplicate)).hasMessageContaining("duplicate");
    }

    private static void assertPolicyRejected(CollectionPolicy policy, String message) {
        ArchivalProperties props = valid();
        props.setCollections(List.of(policy));
        assertThatThrownBy(() -> validate(props)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(message);
    }
}
