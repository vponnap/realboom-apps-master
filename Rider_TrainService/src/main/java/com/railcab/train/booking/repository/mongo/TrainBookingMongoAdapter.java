package com.railcab.train.booking.repository.mongo;

import com.railcab.train.booking.persistence.TrainBookingCurrencies;
import com.railcab.train.config.TrainMoneyProperties;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.persistence.mongo.TenantCriteria;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.booking.persistence.mongo.TrainBookingDocument;
import com.railcab.train.booking.repository.PerformanceStats;
import com.railcab.train.booking.repository.PerformanceTimeRow;
import com.railcab.train.booking.repository.TdrSummaryStats;
import com.railcab.train.booking.repository.TdrTimeRow;
import com.railcab.train.booking.repository.TrainBookingAdminFilter;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.booking.repository.TrainBookingStatusCountRow;
import com.railcab.train.booking.repository.TrainBookingTrendRow;
import com.railcab.train.booking.repository.TrainClassStatsRow;
import com.railcab.train.booking.repository.TrainDashboardTodayStats;
import com.railcab.train.booking.repository.TrainDashboardYesterdayStats;
import com.railcab.train.common.PageResult;
import com.railcab.train.persistence.PageRequests;
import com.railcab.train.persistence.SearchPatterns;
import com.railcab.train.persistence.mongo.MongoSequence;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationExpression;
import org.springframework.data.mongodb.MongoExpression;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * MongoDB implementation of {@link TrainBookingRepository} (collection {@code train_bookings}).
 *
 * <p>Behaves like the SQL adapter: same filters, sort orders and tie-breakers, status codes compared
 * case-insensitively (they are stored upper case), optimistic locking through the document
 * {@code @Version}, and a single-document atomic update for the callback nonce.
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
class TrainBookingMongoAdapter implements TrainBookingRepository {

    private static final String COLLECTION = "train_bookings";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");
    private static final Sort OLDEST_FIRST = Sort.by(Sort.Direction.ASC, "createdAt", "id");

    private final TrainBookingMongoSpringRepository repo;
    private final MongoTemplate mongo;
    private final MongoSequence sequence;
    private final TrainMoneyProperties money;

    TrainBookingMongoAdapter(TrainBookingMongoSpringRepository repo, MongoTemplate mongo, MongoSequence sequence,
                             TrainMoneyProperties money) {
        this.repo = repo;
        this.mongo = mongo;
        this.sequence = sequence;
        this.money = money;
    }

    // ---- basics ----

    @Override
    public TrainBooking save(TrainBooking booking) {
        if (booking.getId() == null && booking.getTenantId() == null) {
            booking.setTenantId(TenantAccess.stamp());
        }
        TrainBookingCurrencies.fill(booking, money.getCurrency());
        TrainBookingDocument doc = TrainBookingMongoMapper.toDocument(booking);
        if (doc.getId() == null) {
            doc.setId(sequence.next(COLLECTION));
            doc.setVersion(null);
            mongo.insert(doc);
        } else {
            mongo.save(doc);
        }
        TrainBookingMongoMapper.copyGenerated(doc, booking);
        return booking;
    }

    @Override
    public TrainBooking saveAndFlush(TrainBooking booking) {
        return save(booking);
    }

    @Override
    public Optional<TrainBooking> findById(Long id) {
        return id == null ? Optional.empty() : repo.findById(id).map(TrainBookingMongoMapper::toEntity).filter(visible());
    }

    @Override
    public Optional<TrainBooking> findByClientTxnId(String clientTxnId) {
        return clientTxnId == null ? Optional.empty()
                : repo.findByClientTxnId(clientTxnId).map(TrainBookingMongoMapper::toEntity).filter(visible());
    }

    @Override
    public Optional<TrainBooking> findByClientTxnIdAndUserId(String clientTxnId, String userId) {
        return clientTxnId == null || userId == null ? Optional.empty()
                : repo.findByClientTxnIdAndUserId(clientTxnId, userId).map(TrainBookingMongoMapper::toEntity).filter(visible());
    }

    @Override
    public boolean existsByClientTxnId(String clientTxnId) {
        return clientTxnId != null && repo.existsByClientTxnId(clientTxnId);
    }

    @Override
    public Optional<TrainBooking> findByPnr(String pnr) {
        return pnr == null ? Optional.empty()
                : repo.findFirstByPnrOrderByIdDesc(pnr).map(TrainBookingMongoMapper::toEntity).filter(visible());
    }

    @Override
    public Optional<TrainBooking> findByRazorpayOrderId(String razorpayOrderId) {
        return razorpayOrderId == null ? Optional.empty()
                : repo.findByRazorpayOrderId(razorpayOrderId).map(TrainBookingMongoMapper::toEntity).filter(visible());
    }

    @Override
    public Optional<TrainBooking> findByRazorpayPaymentId(String razorpayPaymentId) {
        return razorpayPaymentId == null ? Optional.empty()
                : repo.findByRazorpayPaymentId(razorpayPaymentId).map(TrainBookingMongoMapper::toEntity).filter(visible());
    }

    @Override
    public Optional<TrainBooking> findByRefundReference(String refundReference) {
        return refundReference == null ? Optional.empty()
                : repo.findByRefundReference(refundReference).map(TrainBookingMongoMapper::toEntity).filter(visible());
    }

    @Override
    public int consumeCallbackNonce(String clientTxnId, String nonce, OffsetDateTime consumedAt) {
        if (clientTxnId == null || nonce == null) {
            return 0;
        }
        Instant now = TrainBookingMongoMapper.toInstant(consumedAt);
        Query query = new Query(new Criteria().andOperator(
                Criteria.where("clientTxnId").is(clientTxnId),
                Criteria.where("callbackNonce").is(nonce),
                Criteria.where("callbackConsumedAt").is(null)));
        Update update = new Update().set("callbackConsumedAt", now).set("updatedAt", now).inc("version", 1L);
        return (int) mongo.updateFirst(query, update, TrainBookingDocument.class).getModifiedCount();
    }

    // ---- admin lists ----

    @Override
    public PageResult<TrainBooking> searchForAdmin(TrainBookingAdminFilter filter, int page, int size) {
        return pageOf(adminCriteria(filter), PageRequests.of(page, size, NEWEST_FIRST));
    }

    @Override
    public List<TrainBooking> findAllForAdmin(TrainBookingAdminFilter filter, int limit) {
        return find(adminCriteria(filter), PageRequests.of(0, limit, NEWEST_FIRST));
    }

    @Override
    public List<TrainBookingStatusCountRow> countByIrctcBookingStatus() {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(TenantCriteria.visible()),
                Aggregation.group("irctcBookingStatus").count().as("count"));
        List<TrainBookingStatusCountRow> rows = new ArrayList<>();
        for (Document d : mongo.aggregate(agg, TrainBookingDocument.class, Document.class)) {
            rows.add(new TrainBookingStatusCountRow(d.getString("_id"), ((Number) d.get("count")).longValue()));
        }
        return rows;
    }

    // ---- dashboard ----

    @Override
    public TrainDashboardTodayStats findTodayStats(OffsetDateTime from) {
        Criteria window = Criteria.where("createdAt").gte(TrainBookingMongoMapper.toInstant(from));
        return new TrainDashboardTodayStats(
                count(window),
                sumTotal(window),
                count(and(window, Criteria.where("irctcBookingStatus").in(BookingStatusSets.CONFIRMED))),
                count(and(window, Criteria.where("irctcBookingStatus").in(BookingStatusSets.FAILED))),
                count(and(window, Criteria.where("irctcBookingStatus").nin(BookingStatusSets.SETTLED))));
    }

    @Override
    public TrainDashboardYesterdayStats findYesterdayStats(OffsetDateTime from, OffsetDateTime to) {
        Criteria window = Criteria.where("createdAt").gte(TrainBookingMongoMapper.toInstant(from))
                .lt(TrainBookingMongoMapper.toInstant(to));
        return new TrainDashboardYesterdayStats(
                count(window),
                sumTotal(window),
                count(and(window, Criteria.where("irctcBookingStatus").in(BookingStatusSets.CONFIRMED))));
    }

    @Override
    public long countDistinctUsersSince(OffsetDateTime from) {
        return distinctUsers(Criteria.where("createdAt").gte(TrainBookingMongoMapper.toInstant(from)));
    }

    @Override
    public long countDistinctUsersBetween(OffsetDateTime from, OffsetDateTime to) {
        return distinctUsers(Criteria.where("createdAt").gte(TrainBookingMongoMapper.toInstant(from))
                .lt(TrainBookingMongoMapper.toInstant(to)));
    }

    @Override
    public long countByLocalPaymentStatusUpdatedSince(String localPaymentStatus, OffsetDateTime from) {
        return count(new Criteria().andOperator(
                Criteria.where("localPaymentStatus").is(SearchPatterns.upper(localPaymentStatus)),
                Criteria.where("updatedAt").gte(TrainBookingMongoMapper.toInstant(from))));
    }

    @Override
    public List<TrainBookingTrendRow> findTrendSince(OffsetDateTime from) {
        Query q = new Query(and(Criteria.where("createdAt").gte(TrainBookingMongoMapper.toInstant(from)), TenantCriteria.visible()));
        q.fields().include("createdAt", "totalAmount");
        return mongo.find(q, TrainBookingDocument.class).stream()
                .map(d -> new TrainBookingTrendRow(TrainBookingMongoMapper.offset(d.getCreatedAt()), d.getTotalAmount()))
                .toList();
    }

    // ---- reports ----

    @Override
    public TdrSummaryStats findTdrSummaryBetween(OffsetDateTime from, OffsetDateTime to) {
        Criteria cancelled = cancelledBetween(from, to);
        return new TdrSummaryStats(
                count(cancelled),
                count(and(cancelled, Criteria.where("localPaymentStatus").is("REFUNDED"))),
                count(and(cancelled, Criteria.where("localPaymentStatus").ne("REFUNDED"))),
                sumTotal(cancelled));
    }

    @Override
    public List<TdrTimeRow> findTdrTimeSeriesBetween(OffsetDateTime from, OffsetDateTime to) {
        Query q = new Query(and(cancelledBetween(from, to), TenantCriteria.visible()));
        q.fields().include("createdAt", "localPaymentStatus");
        return mongo.find(q, TrainBookingDocument.class).stream()
                .map(d -> new TdrTimeRow(TrainBookingMongoMapper.offset(d.getCreatedAt()), d.getLocalPaymentStatus()))
                .toList();
    }

    @Override
    public List<TrainClassStatsRow> findCancelledClassStatsBetween(OffsetDateTime from, OffsetDateTime to) {
        return classStats(cancelledBetween(from, to));
    }

    @Override
    public List<TrainClassStatsRow> findClassDistributionBetween(OffsetDateTime from, OffsetDateTime to) {
        return classStats(between(from, to));
    }

    @Override
    public PerformanceStats findPerformanceStatsBetween(OffsetDateTime from, OffsetDateTime to) {
        Criteria window = between(from, to);
        Criteria cancelled = and(window, Criteria.where("irctcBookingStatus").in(BookingStatusSets.CANCELLED));
        return new PerformanceStats(
                count(window),
                count(and(window, Criteria.where("irctcBookingStatus").in(BookingStatusSets.CONFIRMED))),
                count(cancelled),
                count(and(cancelled, Criteria.where("localPaymentStatus").is("REFUNDED"))));
    }

    @Override
    public List<PerformanceTimeRow> findPerformanceTimeSeriesBetween(OffsetDateTime from, OffsetDateTime to) {
        Query q = new Query(and(between(from, to), TenantCriteria.visible()));
        q.fields().include("createdAt", "irctcBookingStatus", "localPaymentStatus");
        return mongo.find(q, TrainBookingDocument.class).stream()
                .map(d -> new PerformanceTimeRow(TrainBookingMongoMapper.offset(d.getCreatedAt()),
                        d.getIrctcBookingStatus(), d.getLocalPaymentStatus()))
                .toList();
    }

    // ---- reconciliation / payments / refunds ----

    @Override
    public List<TrainBooking> findDueForReconciliation(OffsetDateTime now, int limit) {
        Criteria c = new Criteria().andOperator(
                Criteria.where("irctcBookingStatus").is("PENDING"),
                new Criteria().orOperator(
                        Criteria.where("nextReconciliationAt").is(null),
                        Criteria.where("nextReconciliationAt").lte(TrainBookingMongoMapper.toInstant(now))));
        return find(c, PageRequests.of(0, limit, OLDEST_FIRST));
    }

    @Override
    public PageResult<TrainBooking> findReconciliationQueue(String irctcBookingStatus, int page, int size) {
        String status = SearchPatterns.upper(irctcBookingStatus);
        Pageable pageable = PageRequests.of(page, size);
        long total = count(Criteria.where("irctcBookingStatus").is(status));
        Document tenantMatch = new Document("$match", tenantFilter());
        // SQL sorts NULLs last on an ascending sort; MongoDB sorts them first, so rank NULLs explicitly.
        Document isNull = new Document("$eq", Arrays.asList(
                new Document("$ifNull", Arrays.asList("$nextReconciliationAt", null)), null));
        List<Document> pipeline = List.of(
                new Document("$match", new Document("irctcBookingStatus", status)),
                tenantMatch,
                new Document("$addFields", new Document("_nullRank",
                        new Document("$cond", Arrays.asList(isNull, 1, 0)))),
                new Document("$sort", new Document("_nullRank", 1).append("nextReconciliationAt", 1)
                        .append("_id", 1)),
                new Document("$skip", pageable.getOffset()),
                new Document("$limit", pageable.getPageSize()));
        List<TrainBooking> content = new ArrayList<>();
        for (Document d : mongo.getCollection(COLLECTION).aggregate(pipeline)) {
            content.add(TrainBookingMongoMapper.toEntity(
                    mongo.getConverter().read(TrainBookingDocument.class, d)));
        }
        return PageResult.from(new PageImpl<>(content, pageable, total));
    }

    @Override
    public List<TrainBooking> findFailedWithCapturedPayment(int limit) {
        Criteria c = new Criteria().andOperator(
                Criteria.where("razorpayPaymentId").ne(null),
                Criteria.where("irctcBookingStatus").in(BookingStatusSets.FAILED));
        return find(c, PageRequests.of(0, limit, NEWEST_FIRST));
    }

    @Override
    public List<TrainBooking> findPaymentPendingCreatedBefore(OffsetDateTime createdBefore, int limit) {
        Criteria c = new Criteria().andOperator(
                Criteria.where("localPaymentStatus").is("PENDING"),
                Criteria.where("razorpayOrderId").ne(null),
                Criteria.where("createdAt").lt(TrainBookingMongoMapper.toInstant(createdBefore)));
        return find(c, PageRequests.of(0, limit, OLDEST_FIRST));
    }

    @Override
    public List<TrainBooking> findPaidAwaitingIrctcUpdatedBefore(OffsetDateTime updatedBefore, int limit) {
        Criteria c = new Criteria().andOperator(
                Criteria.where("localPaymentStatus").is("PAID"),
                Criteria.where("irctcBookingStatus").is("PENDING"),
                Criteria.where("pnr").is(null),
                Criteria.where("updatedAt").lt(TrainBookingMongoMapper.toInstant(updatedBefore)));
        return find(c, PageRequests.of(0, limit, Sort.by(Sort.Direction.ASC, "updatedAt", "id")));
    }

    @Override
    public List<TrainBooking> findStuckRefunds(int limit) {
        Criteria c = new Criteria().andOperator(
                Criteria.where("pnr").is(null),
                Criteria.where("localPaymentStatus").is("PAID"));
        return find(c, PageRequests.of(0, limit, NEWEST_FIRST));
    }

    @Override
    public List<TrainBooking> findRefundEligible(int limit) {
        Criteria c = new Criteria().orOperator(
                Criteria.where("localPaymentStatus").is("REFUNDED"),
                Criteria.where("irctcBookingStatus").in(BookingStatusSets.CANCELLED));
        return find(c, PageRequests.of(0, limit, NEWEST_FIRST));
    }

    @Override
    public List<TrainBooking> findTdrPending(int limit) {
        Criteria c = new Criteria().andOperator(
                Criteria.where("irctcBookingStatus").in(BookingStatusSets.CANCELLED),
                Criteria.where("localPaymentStatus").ne("REFUNDED"));
        return find(c, PageRequests.of(0, limit, NEWEST_FIRST));
    }

    @Override
    public List<TrainBooking> findByRefundStatus(String refundStatus, int limit) {
        return find(Criteria.where("refundStatus").is(SearchPatterns.upper(refundStatus)),
                PageRequests.of(0, limit, OLDEST_FIRST));
    }

    @Override
    public List<TrainBooking> findFlaggedForRefund(int limit) {
        Criteria c = new Criteria().andOperator(
                Criteria.where("refundFlaggedAt").ne(null),
                Criteria.where("refundStatus").in(BookingStatusSets.REFUND_OPEN));
        return find(c, PageRequests.of(0, limit, Sort.by(Sort.Direction.ASC, "refundFlaggedAt", "id")));
    }

    // ---- user ticket tabs ----

    @Override
    public List<TrainBooking> findUpcomingForUser(String userId, LocalDate today, List<String> excludedStatuses,
                                                  int page, int size) {
        List<String> excluded = SearchPatterns.upperNonEmpty(excludedStatuses);
        Criteria c = new Criteria().andOperator(
                Criteria.where("userId").is(userId),
                Criteria.where("journeyDate").gte(TrainBookingMongoMapper.date(today)),
                Criteria.where("irctcBookingStatus").nin(excluded),
                Criteria.where("localPaymentStatus").nin(excluded));
        return find(c, PageRequests.of(page, size, Sort.by(Sort.Direction.ASC, "journeyDate", "id")));
    }

    @Override
    public List<TrainBooking> findPastForUser(String userId, LocalDate today, List<String> excludedStatuses,
                                              int page, int size) {
        List<String> excluded = SearchPatterns.upperNonEmpty(excludedStatuses);
        Criteria c = new Criteria().andOperator(
                Criteria.where("userId").is(userId),
                Criteria.where("journeyDate").lt(TrainBookingMongoMapper.date(today)),
                Criteria.where("irctcBookingStatus").nin(excluded),
                Criteria.where("localPaymentStatus").nin(excluded));
        return find(c, PageRequests.of(page, size, Sort.by(Sort.Direction.DESC, "journeyDate", "id")));
    }

    @Override
    public List<TrainBooking> findCanceledForUser(String userId, List<String> canceledStatuses, int page, int size) {
        List<String> canceled = SearchPatterns.upperNonEmpty(canceledStatuses);
        Criteria c = new Criteria().andOperator(
                Criteria.where("userId").is(userId),
                new Criteria().orOperator(
                        Criteria.where("irctcBookingStatus").in(canceled),
                        Criteria.where("localPaymentStatus").in(canceled)));
        return find(c, PageRequests.of(page, size, Sort.by(Sort.Direction.ASC, "journeyDate", "id")));
    }

    @Override
    public PageResult<TrainBooking> findByUserId(String userId, int page, int size) {
        return pageOf(Criteria.where("userId").is(userId), PageRequests.of(page, size, NEWEST_FIRST));
    }

    // ---- helpers ----

    /** Another organization's booking looks absent. */
    private static java.util.function.Predicate<TrainBooking> visible() {
        return booking -> TenantAccess.canSee(booking.getTenantId());
    }

    /** The caller's tenant limit as a raw filter document (for pipelines that bypass {@link Criteria}). */
    private Document tenantFilter() {
        return TenantCriteria.visible().getCriteriaObject();
    }

    private List<TrainBooking> find(Criteria criteria, Pageable pageable) {
        return mongo.find(new Query(TenantCriteria.and(criteria)).with(pageable), TrainBookingDocument.class).stream()
                .map(TrainBookingMongoMapper::toEntity).toList();
    }

    private PageResult<TrainBooking> pageOf(Criteria criteria, Pageable pageable) {
        long total = count(criteria);
        return PageResult.from(new PageImpl<>(find(criteria, pageable), pageable, total));
    }

    private long count(Criteria criteria) {
        return mongo.count(new Query(TenantCriteria.and(criteria)), TrainBookingDocument.class);
    }

    private static Criteria and(Criteria first, Criteria second) {
        return new Criteria().andOperator(first, second);
    }

    private static Criteria between(OffsetDateTime from, OffsetDateTime to) {
        return Criteria.where("createdAt").gte(TrainBookingMongoMapper.toInstant(from))
                .lte(TrainBookingMongoMapper.toInstant(to));
    }

    private static Criteria cancelledBetween(OffsetDateTime from, OffsetDateTime to) {
        return and(Criteria.where("irctcBookingStatus").in(BookingStatusSets.CANCELLED), between(from, to));
    }

    private long distinctUsers(Criteria criteria) {
        return mongo.findDistinct(new Query(TenantCriteria.and(criteria)), "userId", TrainBookingDocument.class, String.class).size();
    }

    private BigDecimal sumTotal(Criteria criteria) {
        Aggregation agg = Aggregation.newAggregation(Aggregation.match(TenantCriteria.and(criteria)),
                Aggregation.group().sum("totalAmount").as("sum"));
        for (Document d : mongo.aggregate(agg, TrainBookingDocument.class, Document.class)) {
            return toBigDecimal(d.get("sum"));
        }
        return BigDecimal.ZERO;
    }

    private List<TrainClassStatsRow> classStats(Criteria criteria) {
        Aggregation agg = Aggregation.newAggregation(Aggregation.match(TenantCriteria.and(criteria)),
                Aggregation.group("jClass").count().as("count").sum("totalAmount").as("amount"));
        List<TrainClassStatsRow> rows = new ArrayList<>();
        for (Document d : mongo.aggregate(agg, TrainBookingDocument.class, Document.class)) {
            rows.add(new TrainClassStatsRow(d.getString("_id"), ((Number) d.get("count")).longValue(),
                    toBigDecimal(d.get("amount"))));
        }
        rows.sort(Comparator.comparingLong(TrainClassStatsRow::count).reversed()
                .thenComparing(TrainClassStatsRow::jClass, Comparator.nullsLast(Comparator.naturalOrder())));
        return rows;
    }

    private static BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof Decimal128 d) {
            return d.bigDecimalValue();
        }
        return new BigDecimal(value.toString());
    }

    private static Criteria adminCriteria(TrainBookingAdminFilter filter) {
        TrainBookingAdminFilter f = filter == null ? TrainBookingAdminFilter.none() : filter;
        List<Criteria> all = new ArrayList<>();
        if (SearchPatterns.hasAny(f.includeStatuses())) {
            all.add(Criteria.where("irctcBookingStatus").in(SearchPatterns.upperNonEmpty(f.includeStatuses())));
        }
        if (SearchPatterns.hasAny(f.excludeStatuses())) {
            all.add(Criteria.where("irctcBookingStatus").nin(SearchPatterns.upperNonEmpty(f.excludeStatuses())));
        }
        if (f.journeyFrom() != null) {
            all.add(Criteria.where("journeyDate").gte(TrainBookingMongoMapper.date(f.journeyFrom())));
        }
        if (f.journeyTo() != null) {
            all.add(Criteria.where("journeyDate").lte(TrainBookingMongoMapper.date(f.journeyTo())));
        }
        if (f.travelClass() != null && !f.travelClass().isBlank()) {
            all.add(Criteria.where("jClass").is(SearchPatterns.upper(f.travelClass())));
        }
        if (SearchPatterns.hasAny(f.includePaymentStatuses())) {
            all.add(Criteria.where("localPaymentStatus").in(SearchPatterns.upperNonEmpty(f.includePaymentStatuses())));
        }
        if (SearchPatterns.hasAny(f.excludePaymentStatuses())) {
            all.add(Criteria.where("localPaymentStatus").nin(SearchPatterns.upperNonEmpty(f.excludePaymentStatuses())));
        }
        if (f.search() != null && !f.search().isBlank()) {
            String quoted = Pattern.quote(f.search().trim());
            Pattern pattern = Pattern.compile(quoted, Pattern.CASE_INSENSITIVE);
            List<Criteria> any = new ArrayList<>();
            for (String field : List.of("pnr", "clientTxnId", "trainNo", "userId", "irctcUserLogin",
                    "contactMobile", "contactEmail")) {
                any.add(Criteria.where(field).regex(pattern));
            }
            // The internal id is numeric: match its text form, like the SQL adapter's cast(id as text) LIKE.
            any.add(Criteria.expr(AggregationExpression.from(MongoExpression.create(
                    "{ $regexMatch: { input: { $toString: '$_id' }, regex: ?0, options: 'i' } }", quoted))));
            all.add(new Criteria().orOperator(any));
        }
        return all.isEmpty() ? new Criteria() : new Criteria().andOperator(all);
    }
}
