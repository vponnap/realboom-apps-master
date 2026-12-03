package com.railcab.train.traveluser.repository.mongo;

import com.railcab.train.persistence.mongo.TenantCriteria;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.common.PageResult;
import com.railcab.train.persistence.PageRequests;
import com.railcab.train.persistence.mongo.MongoSequence;
import com.railcab.train.traveluser.persistence.TravelUser;
import com.railcab.train.traveluser.persistence.mongo.TravelUserDocument;
import com.railcab.train.traveluser.repository.TravelUserRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** MongoDB implementation of {@link TravelUserRepository}; the default ({@code railcab.train.persistence.type=mongo}). */
@Repository
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
class TravelUserMongoAdapter implements TravelUserRepository {

    private static final String COLLECTION = "travel_users";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final MongoTemplate mongo;
    private final MongoSequence sequence;
    private final TravelUserMongoSpringRepository repository;

    /**
     * Creates the adapter.
     *
     * @param mongo      the Mongo template
     * @param sequence   the id sequence
     * @param repository the Spring Data repository
     */
    TravelUserMongoAdapter(MongoTemplate mongo, MongoSequence sequence, TravelUserMongoSpringRepository repository) {
        this.mongo = mongo;
        this.sequence = sequence;
        this.repository = repository;
    }

    @Override
    public TravelUser save(TravelUser t) {
        Instant now = Instant.now();
        if (t.getId() == null && t.getTenantId() == null) {
            t.setTenantId(TenantAccess.stamp());
        }
        TravelUserDocument doc = toDocument(t);
        doc.setUpdatedAt(now);
        if (t.getId() == null) {
            doc.setId(sequence.next(COLLECTION));
            doc.setCreatedAt(now);
            doc = mongo.insert(doc);
        } else {
            doc = mongo.save(doc);
        }
        t.setId(doc.getId());
        t.setCreatedAt(toOffset(doc.getCreatedAt()));
        t.setUpdatedAt(toOffset(doc.getUpdatedAt()));
        return t;
    }

    @Override
    public Optional<TravelUser> findById(Long id) {
        return repository.findById(id).map(TravelUserMongoAdapter::toEntity).filter(t -> TenantAccess.canSee(t.getTenantId()));
    }

    @Override
    public Optional<TravelUser> findByIdAndUserId(Long id, String userId) {
        Query q = new Query(Criteria.where("id").is(id).and("userId").is(userId));
        return Optional.ofNullable(mongo.findOne(q, TravelUserDocument.class)).map(TravelUserMongoAdapter::toEntity)
                .filter(t -> TenantAccess.canSee(t.getTenantId()));
    }

    @Override
    public List<TravelUser> findByUserId(String userId) {
        Query q = new Query(TenantCriteria.and(Criteria.where("userId").is(userId), TenantCriteria.SNAKE_FIELD))
                .with(Sort.by(Sort.Direction.ASC, "createdAt", "id"));
        return mongo.find(q, TravelUserDocument.class).stream().map(TravelUserMongoAdapter::toEntity).toList();
    }

    @Override
    public long countByUserId(String userId) {
        return mongo.count(new Query(TenantCriteria.and(Criteria.where("userId").is(userId), TenantCriteria.SNAKE_FIELD)),
                TravelUserDocument.class);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }

    @Override
    public PageResult<TravelUser> searchForAdmin(String gender, String search, int page, int size) {
        List<Criteria> all = new ArrayList<>();
        String genderRegex = genderRegex(gender);
        if (genderRegex != null) {
            all.add(Criteria.where("gender").regex(Pattern.compile(genderRegex, Pattern.CASE_INSENSITIVE)));
        }
        if (search != null && !search.isBlank()) {
            Pattern p = Pattern.compile(Pattern.quote(search.trim()), Pattern.CASE_INSENSITIVE);
            all.add(new Criteria().orOperator(
                    Criteria.where("fullName").regex(p),
                    Criteria.where("userId").regex(p)));
        }
        Query q = new Query(TenantCriteria.and(all.isEmpty() ? new Criteria() : new Criteria().andOperator(all), TenantCriteria.SNAKE_FIELD));
        Pageable pageable = PageRequests.of(page, size, NEWEST_FIRST);
        long total = mongo.count(q, TravelUserDocument.class);
        List<TravelUser> content = mongo.find(q.with(pageable), TravelUserDocument.class)
                .stream().map(TravelUserMongoAdapter::toEntity).toList();
        return PageResult.from(new PageImpl<>(content, pageable, total));
    }

    /** Anchored, case-insensitive alternatives for the gender bucket; null means no filter. */
    private static String genderRegex(String gender) {
        if (gender == null) {
            return null;
        }
        return switch (gender.trim().toLowerCase(Locale.ROOT)) {
            case "male" -> "^(?:male|m)$";
            case "female" -> "^(?:female|f)$";
            case "other" -> "^other$";
            default -> null;
        };
    }

    private static TravelUserDocument toDocument(TravelUser t) {
        TravelUserDocument d = new TravelUserDocument();
        d.setId(t.getId());
        d.setTenantId(t.getTenantId());
        d.setUserId(t.getUserId());
        d.setFullName(t.getFullName());
        d.setAge(t.getAge());
        d.setGender(t.getGender());
        d.setNationality(t.getNationality());
        d.setBerthPreference(t.getBerthPreference());
        d.setChildBerthFlag(t.getChildBerthFlag());
        d.setBedrollChoice(t.getBedrollChoice());
        d.setPassengerFoodChoice(t.getPassengerFoodChoice());
        d.setCreatedAt(t.getCreatedAt() == null ? null : t.getCreatedAt().toInstant());
        d.setCreatedBy(t.getCreatedBy());
        d.setUpdatedBy(t.getUpdatedBy());
        return d;
    }

    private static TravelUser toEntity(TravelUserDocument d) {
        TravelUser t = new TravelUser();
        t.setId(d.getId());
        t.setTenantId(d.getTenantId());
        t.setUserId(d.getUserId());
        t.setFullName(d.getFullName());
        t.setAge(d.getAge());
        t.setGender(d.getGender());
        t.setNationality(d.getNationality());
        t.setBerthPreference(d.getBerthPreference());
        t.setChildBerthFlag(d.getChildBerthFlag());
        t.setBedrollChoice(d.getBedrollChoice());
        t.setPassengerFoodChoice(d.getPassengerFoodChoice());
        t.setCreatedAt(toOffset(d.getCreatedAt()));
        t.setUpdatedAt(toOffset(d.getUpdatedAt()));
        t.setCreatedBy(d.getCreatedBy());
        t.setUpdatedBy(d.getUpdatedBy());
        return t;
    }

    private static OffsetDateTime toOffset(Instant t) {
        return t == null ? null : t.atOffset(ZoneOffset.UTC);
    }
}
