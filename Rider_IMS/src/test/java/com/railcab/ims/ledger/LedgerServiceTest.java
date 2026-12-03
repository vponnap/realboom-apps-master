package com.railcab.ims.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.InsufficientStockException;
import com.railcab.ims.enums.ImsEnums.ItemType;
import com.railcab.ims.enums.ImsEnums.LocationLevel;
import com.railcab.ims.enums.ImsEnums.LocationStatus;
import com.railcab.ims.enums.ImsEnums.LocationType;
import com.railcab.ims.enums.ImsEnums.MixingRule;
import com.railcab.ims.enums.ImsEnums.SystemBucket;
import com.railcab.ims.enums.ImsEnums.TrackingMode;
import com.railcab.ims.item.Item;
import com.railcab.ims.item.ItemRepository;
import com.railcab.ims.legalentity.LegalEntity;
import com.railcab.ims.legalentity.LegalEntityRepository;
import com.railcab.ims.location.Location;
import com.railcab.ims.location.LocationRepository;

class LedgerServiceTest {

    private MovementRepository movementRepository;
    private MovementSetRepository movementSetRepository;
    private StockBucketBalanceRepository balanceRepository;
    private ReasonCodeRepository reasonCodeRepository;
    private ItemRepository itemRepository;
    private LocationRepository locationRepository;
    private LegalEntityRepository legalEntityRepository;
    private LedgerService service;

    private final Item item = Item.builder().id("item-1").sku("SKU-1").itemType(ItemType.STOCKED)
            .trackingMode(TrackingMode.NONE).build();
    private final Location location = Location.builder().id("loc-1").siteId("site-1").parentId("site-1")
            .code("RCV-01").locationType(LocationType.RECEIVING).level(LocationLevel.BIN)
            .mixingRule(MixingRule.ANY).status(LocationStatus.ACTIVE).build();

    @BeforeEach
    void setUp() {
        movementRepository = mock(MovementRepository.class);
        movementSetRepository = mock(MovementSetRepository.class);
        balanceRepository = mock(StockBucketBalanceRepository.class);
        reasonCodeRepository = mock(ReasonCodeRepository.class);
        itemRepository = mock(ItemRepository.class);
        locationRepository = mock(LocationRepository.class);
        legalEntityRepository = mock(LegalEntityRepository.class);
        AuditRecorder auditRecorder = mock(AuditRecorder.class);
        DomainEventPublisher eventPublisher = mock(DomainEventPublisher.class);
        TrackingPort trackingPort = mock(TrackingPort.class);
        when(trackingPort.checkAllowed(anyString(), any(), any())).thenReturn(TrackingPort.CheckResult.permit());
        CostingPort costingPort = mock(CostingPort.class);
        when(costingPort.checkPeriodOpen(anyString(), any())).thenReturn(CostingPort.PeriodCheckResult.permit());

        service = new LedgerService(movementRepository, movementSetRepository, balanceRepository,
                reasonCodeRepository, itemRepository, locationRepository, legalEntityRepository, eventPublisher,
                auditRecorder, trackingPort, costingPort);

        when(movementSetRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(movementSetRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(reasonCodeRepository.findByCode("PO-RCPT"))
                .thenReturn(Optional.of(ReasonCode.builder().code("PO-RCPT").description("Receipt").active(true).build()));
        when(itemRepository.findById("item-1")).thenReturn(Optional.of(item));
        when(locationRepository.findById("loc-1")).thenReturn(Optional.of(location));
        when(movementRepository.append(any())).thenAnswer(inv -> inv.getArgument(0));
        when(balanceRepository.applyDelta(any(), any())).thenAnswer(inv -> StockBucketBalance.builder()
                .bucketKey(((MovementEndpoint) inv.getArgument(0)).bucketKey())
                .quantity((BigDecimal) inv.getArgument(1)).updatedAt(Instant.now()).build());
    }

    private LedgerServiceUseCase.EndpointInput supplier() {
        return new LedgerServiceUseCase.EndpointInput(SystemBucket.SUPPLIER, null, null, null, "item-1", null, null,
                null, null);
    }

    private LedgerServiceUseCase.EndpointInput destBucket() {
        return new LedgerServiceUseCase.EndpointInput(null, "ent-1", "site-1", "loc-1", "item-1", null, null, null, null);
    }

    @Test
    void postsAReceiptFromSupplierAndMaterialisesTheDestinationBalance() {
        var line = new LedgerServiceUseCase.LineInput(supplier(), destBucket(), new BigDecimal("10"), null, null);
        var input = new LedgerServiceUseCase.PostInput("idem-1", LocalDate.now(), "PO-RCPT", "GRN-001",
                List.of(line), "alice", null);

        var output = service.post(input);

        assertThat(output.movements()).hasSize(1);
        verify(balanceRepository, times(1)).applyDelta(any(), any());
        verify(movementRepository).append(any());
    }

    @Test
    void repeatingAnIdempotencyKeyReturnsTheOriginalResultWithoutReposting() {
        MovementSet existing = MovementSet.builder().id("set-1").idempotencyKey("idem-1")
                .postedAt(Instant.now()).actorId("alice").build();
        when(movementSetRepository.findByIdempotencyKey("idem-1")).thenReturn(Optional.of(existing));
        when(movementRepository.findByMovementSetId("set-1")).thenReturn(List.of());

        var line = new LedgerServiceUseCase.LineInput(supplier(), destBucket(), new BigDecimal("10"), null, null);
        var input = new LedgerServiceUseCase.PostInput("idem-1", LocalDate.now(), "PO-RCPT", "GRN-001",
                List.of(line), "alice", null);

        var output = service.post(input);

        assertThat(output.movementSet().getId()).isEqualTo("set-1");
        verify(movementRepository, never()).append(any());
        verify(balanceRepository, never()).applyDelta(any(), any());
    }

    @Test
    void issuingMoreThanAvailableFailsWhenNegativeStockIsNotAllowed() {
        when(balanceRepository.findByBucketKey(anyString()))
                .thenReturn(Optional.of(StockBucketBalance.builder().quantity(new BigDecimal("5")).build()));
        when(legalEntityRepository.findById("ent-1"))
                .thenReturn(Optional.of(LegalEntity.builder().id("ent-1").allowNegativeStock(false).build()));
        when(reasonCodeRepository.findByCode("ADJ-SCRAP"))
                .thenReturn(Optional.of(ReasonCode.builder().code("ADJ-SCRAP").description("Scrap").active(true).build()));

        var line = new LedgerServiceUseCase.LineInput(destBucket(),
                new LedgerServiceUseCase.EndpointInput(SystemBucket.SCRAP, null, null, null, "item-1", null, null, null, null),
                new BigDecimal("10"), null, null);
        var input = new LedgerServiceUseCase.PostInput("idem-2", LocalDate.now(), "ADJ-SCRAP", null,
                List.of(line), "alice", null);

        assertThatThrownBy(() -> service.post(input)).isInstanceOf(InsufficientStockException.class);
    }
}
