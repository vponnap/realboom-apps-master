package com.railcab.train.traveluser.repository.mongo;

import com.railcab.train.persistence.mongo.MongoPersistenceTest;
import com.railcab.train.traveluser.persistence.TravelUser;
import com.railcab.train.traveluser.repository.TravelUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@MongoPersistenceTest
class TravelUserMongoAdapterTest {

    @Autowired
    private TravelUserRepository travellers;
    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void clean() {
        mongo.remove(new org.springframework.data.mongodb.core.query.Query(), "travel_users");
    }

    private static TravelUser traveller(String userId, String name, String gender) {
        TravelUser t = new TravelUser();
        t.setUserId(userId);
        t.setFullName(name);
        t.setAge(30);
        t.setGender(gender);
        return t;
    }

    @Test
    void travelUsersAreOwnedAndFilterable() {
        TravelUser a = travellers.save(traveller("u1", "Asha Rao", "F"));
        travellers.save(traveller("u1", "Bala Iyer", "Male"));
        travellers.save(traveller("u2", "Chitra Das", "Other"));

        assertThat(travellers.findByUserId("u1")).extracting(TravelUser::getFullName)
                .containsExactly("Asha Rao", "Bala Iyer");
        assertThat(travellers.countByUserId("u1")).isEqualTo(2);
        assertThat(travellers.findByIdAndUserId(a.getId(), "u2")).isEmpty();
        assertThat(travellers.findByIdAndUserId(a.getId(), "u1")).isPresent();
        assertThat(travellers.searchForAdmin("Female", null, 0, 10).content()).extracting(TravelUser::getFullName)
                .containsExactly("Asha Rao");
        assertThat(travellers.searchForAdmin("Male", null, 0, 10).totalElements()).isEqualTo(1);
        assertThat(travellers.searchForAdmin("Other", null, 0, 10).totalElements()).isEqualTo(1);
        assertThat(travellers.searchForAdmin("All", null, 0, 10).totalElements()).isEqualTo(3);
        assertThat(travellers.searchForAdmin(null, "iyer", 0, 10).totalElements()).isEqualTo(1);
        assertThat(travellers.searchForAdmin("Male", "iyer", 0, 10).totalElements()).isEqualTo(1);
        assertThat(travellers.searchForAdmin("Female", "iyer", 0, 10).totalElements()).isZero();
        assertThat(travellers.searchForAdmin(null, "U2", 0, 10).totalElements()).isEqualTo(1);
        travellers.deleteById(a.getId());
        travellers.deleteById(a.getId());
        assertThat(travellers.findById(a.getId())).isEmpty();
    }

    @Test
    void defaultsRoundTripAndAdminListIsNewestFirst() {
        TravelUser first = travellers.save(traveller("u1", "First", "Male"));
        TravelUser second = travellers.save(traveller("u1", "Second", "Male"));
        TravelUser loaded = travellers.findById(first.getId()).orElseThrow();
        assertThat(loaded.getNationality()).isEqualTo("India");
        assertThat(loaded.getBerthPreference()).isEqualTo("No Preference");
        assertThat(loaded.getPassengerFoodChoice()).isEqualTo("D");
        assertThat(loaded.getChildBerthFlag()).isFalse();
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(travellers.searchForAdmin(null, null, 0, 10).content()).extracting(TravelUser::getId)
                .containsExactly(second.getId(), first.getId());
    }
}
