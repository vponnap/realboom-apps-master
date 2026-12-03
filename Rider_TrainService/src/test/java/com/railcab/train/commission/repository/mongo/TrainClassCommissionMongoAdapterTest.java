package com.railcab.train.commission.repository.mongo;

import com.railcab.train.commission.persistence.TrainClassCommission;
import com.railcab.train.commission.repository.TrainClassCommissionRepository;
import com.railcab.train.persistence.mongo.MongoPersistenceTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@MongoPersistenceTest
class TrainClassCommissionMongoAdapterTest {

    @Autowired
    private TrainClassCommissionRepository commissions;
    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void clean() {
        mongo.remove(new org.springframework.data.mongodb.core.query.Query(), "train_class_commissions");
    }

    private static TrainClassCommission commission(String code, String value) {
        TrainClassCommission c = new TrainClassCommission();
        c.setClassCode(code);
        c.setCommissionValue(new BigDecimal(value));
        return c;
    }

    @Test
    void commissionsAreUniquePerClassAndOrdered() {
        commissions.save(commission("SL", "2.000"));
        commissions.save(commission("3A", "1.500"));
        assertThat(commissions.findAllOrderByClassCode()).extracting(TrainClassCommission::getClassCode)
                .containsExactly("3A", "SL");
        assertThat(commissions.findByClassCode("SL").orElseThrow().getCommissionValue()).isEqualByComparingTo("2");
        assertThat(commissions.findByClassCode("SL").orElseThrow().getCommissionType()).isEqualTo("percentage");
        assertThat(commissions.existsByClassCode("3A")).isTrue();
        assertThat(commissions.existsByClassCode("1A")).isFalse();
        assertThatThrownBy(() -> commissions.save(commission("SL", "9.000")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void updateDeleteAndExists() {
        TrainClassCommission saved = commissions.save(commission("2A", "3.000"));
        assertThat(commissions.existsById(saved.getId())).isTrue();
        TrainClassCommission loaded = commissions.findById(saved.getId()).orElseThrow();
        loaded.setCommissionValue(new BigDecimal("4.250"));
        commissions.save(loaded);
        assertThat(commissions.findById(saved.getId()).orElseThrow().getCommissionValue()).isEqualByComparingTo("4.25");
        assertThat(commissions.findAllOrderByClassCode()).hasSize(1);
        commissions.deleteById(saved.getId());
        commissions.deleteById(saved.getId());
        assertThat(commissions.existsById(saved.getId())).isFalse();
        assertThat(commissions.findById(saved.getId())).isEmpty();
    }

    @Test
    void aFlatCommissionIsStoredWithACurrency_aPercentageWithout_andAnOldFlatDocumentReadsAsInr() {
        TrainClassCommission flat = commission("1A", "25.000");
        flat.setCommissionType("flat");
        TrainClassCommission savedFlat = commissions.save(flat);
        TrainClassCommission savedPct = commissions.save(commission("SL", "2.000"));

        assertThat(commissions.findById(savedFlat.getId()).orElseThrow().getCommissionValueCurrency()).isEqualTo("INR");
        assertThat(commissions.findById(savedPct.getId()).orElseThrow().getCommissionValueCurrency()).isNull();

        mongo.updateFirst(org.springframework.data.mongodb.core.query.Query.query(
                        org.springframework.data.mongodb.core.query.Criteria.where("_id").is(savedFlat.getId())),
                new org.springframework.data.mongodb.core.query.Update().unset("commission_value_currency"), "train_class_commissions");
        assertThat(commissions.findById(savedFlat.getId()).orElseThrow().getCommissionValueCurrency()).isEqualTo("INR");
    }
}
