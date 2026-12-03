package com.railcab.ims.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.enums.ImsEnums.ItemStatus;
import com.railcab.ims.enums.ImsEnums.ItemType;
import com.railcab.ims.enums.ImsEnums.TrackingMode;

class ItemServiceTest {

    private ItemRepository repository;
    private ItemStockStatusPort stockStatusPort;
    private ItemService service;

    @BeforeEach
    void setUp() {
        repository = mock(ItemRepository.class);
        stockStatusPort = mock(ItemStockStatusPort.class);
        AuditRecorder auditRecorder = mock(AuditRecorder.class);
        service = new ItemService(repository, stockStatusPort, auditRecorder);
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private Item completeDraft() {
        return Item.builder()
                .id("i-1").sku("SKU-1").description("Widget").itemType(ItemType.STOCKED)
                .baseUom("EA").trackingMode(TrackingMode.NONE).categoryId("cat-1")
                .status(ItemStatus.DRAFT).version(0)
                .audit(AuditInfo.createdBy("alice", Instant.now()))
                .build();
    }

    @Test
    void submitRejectsAnIncompleteDraft() {
        Item incomplete = Item.builder().id("i-1").status(ItemStatus.DRAFT)
                .audit(AuditInfo.createdBy("alice", Instant.now())).build();
        when(repository.findById("i-1")).thenReturn(java.util.Optional.of(incomplete));

        assertThatThrownBy(() -> service.submit(new ItemServiceUseCase.SubmitInput("i-1", "alice")))
                .isInstanceOf(BusinessRuleViolationException.class)
                .satisfies(ex -> assertThat(((BusinessRuleViolationException) ex).ruleId()).isEqualTo("FR-ITM-006"));
    }

    @Test
    void approveRejectsTheAuthorOfTheDraft() {
        Item pending = completeDraft().toBuilder().status(ItemStatus.PENDING_APPROVAL)
                .audit(AuditInfo.createdBy("alice", Instant.now())).build();
        when(repository.findById("i-1")).thenReturn(java.util.Optional.of(pending));

        assertThatThrownBy(() -> service.approve(new ItemServiceUseCase.ApproveInput("i-1", "alice")))
                .isInstanceOf(BusinessRuleViolationException.class)
                .satisfies(ex -> assertThat(((BusinessRuleViolationException) ex).ruleId()).isEqualTo("FR-ITM-007"));
    }

    @Test
    void approveSucceedsForADifferentApprover() {
        Item pending = completeDraft().toBuilder().status(ItemStatus.PENDING_APPROVAL)
                .audit(AuditInfo.createdBy("alice", Instant.now())).build();
        when(repository.findById("i-1")).thenReturn(java.util.Optional.of(pending));

        Item approved = service.approve(new ItemServiceUseCase.ApproveInput("i-1", "bob")).item();
        assertThat(approved.getStatus()).isEqualTo(ItemStatus.ACTIVE);
        assertThat(approved.getVersion()).isEqualTo(1);
    }

    @Test
    void discontinueBlockedWhileOnHandStockExistsUnlessOverridden() {
        Item active = completeDraft().toBuilder().status(ItemStatus.ACTIVE).build();
        when(repository.findById("i-1")).thenReturn(java.util.Optional.of(active));
        when(stockStatusPort.isOnHandZero("i-1")).thenReturn(false);

        assertThatThrownBy(() -> service.discontinue(new ItemServiceUseCase.DiscontinueInput("i-1", null, false, "bob")))
                .isInstanceOf(BusinessRuleViolationException.class)
                .satisfies(ex -> assertThat(((BusinessRuleViolationException) ex).ruleId()).isEqualTo("FR-ITM-013"));

        Item discontinued = service.discontinue(
                new ItemServiceUseCase.DiscontinueInput("i-1", "clearing excess stock", true, "bob")).item();
        assertThat(discontinued.getStatus()).isEqualTo(ItemStatus.DISCONTINUED);
    }

    @Test
    void baseUomImmutableOnceAMovementExists() {
        Item active = completeDraft().toBuilder().status(ItemStatus.ACTIVE).build();
        when(repository.findById("i-1")).thenReturn(java.util.Optional.of(active));
        when(stockStatusPort.hasAnyMovement("i-1")).thenReturn(true);

        assertThatThrownBy(() -> service.update(new ItemServiceUseCase.UpdateInput("i-1", "Widget", "CASE",
                TrackingMode.NONE, false, null, "cat-1", null, null, "bob")))
                .isInstanceOf(BusinessRuleViolationException.class)
                .satisfies(ex -> assertThat(((BusinessRuleViolationException) ex).ruleId()).isEqualTo("FR-ITM-005"));
    }
}
