package com.rider.admin.support.service;

import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.support.dto.HelpdeskMessageResponse;
import com.rider.admin.support.dto.HelpdeskTicketCreateRequest;
import com.rider.admin.support.dto.HelpdeskTicketPage;
import com.rider.admin.support.dto.HelpdeskTicketResponse;
import com.rider.admin.support.model.MessageSender;
import com.rider.admin.support.model.RequesterType;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.model.TicketCategory;
import com.rider.admin.support.model.TicketMessage;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Self-service tickets: create, list, read, thread, replies, isolation per requester and organization. */
class HelpdeskServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-04T10:00:00Z");
    private static final HelpdeskRequester ASHA = new HelpdeskRequester("cust-1", RequesterType.CUSTOMER, "org-a", "Asha");
    private static final HelpdeskRequester RAVI = new HelpdeskRequester("drv-1", RequesterType.DRIVER, "org-a", "Ravi");
    private static final HelpdeskRequester ASHA_OTHER_ORG = new HelpdeskRequester("cust-1", RequesterType.CUSTOMER, "org-b", "Asha");

    private InMemorySupportTicketRepository repo;
    private MutableClock clock;
    private HelpdeskService service;

    /** A clock the test can move forward. */
    private static final class MutableClock extends Clock {
        private Instant now = NOW;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @BeforeEach
    void setUp() {
        repo = new InMemorySupportTicketRepository();
        clock = new MutableClock();
        service = new HelpdeskService(repo, clock);
    }

    private HelpdeskTicketResponse open(HelpdeskRequester who, String subject) {
        HelpdeskTicketResponse t = service.create(who,
                new HelpdeskTicketCreateRequest(" " + subject + " ", "RIDE", " Driver was rude ", "ride-9"));
        clock.now = clock.now.plus(Duration.ofMinutes(1));
        return t;
    }

    @Test
    void createStoresTheRequesterFromTheTokenAndTheFirstMessage() {
        HelpdeskTicketResponse created = open(ASHA, "Rude driver");

        assertThat(created.subject()).isEqualTo("Rude driver");
        assertThat(created.category()).isEqualTo("RIDE");
        assertThat(created.status()).isEqualTo("OPEN");
        assertThat(created.rideId()).isEqualTo("ride-9");
        assertThat(created.lastMessageAt()).isEqualTo(NOW);
        assertThat(created.createdAt()).isEqualTo(NOW);
        assertThat(created.unreadForRequester()).isFalse();

        SupportTicket stored = repo.rows.get(created.id());
        assertThat(stored.getTenantId()).isEqualTo("org-a");
        assertThat(stored.getRequesterId()).isEqualTo("cust-1");
        assertThat(stored.getRequesterType()).isEqualTo(RequesterType.CUSTOMER);
        assertThat(stored.getRaisedByType()).isEqualTo("USER");
        assertThat(stored.getCategory()).isEqualTo(TicketCategory.RIDE);
        assertThat(stored.getIssueType()).isEqualTo("RIDE");
        assertThat(stored.isUnreadForStaff()).isTrue();
        assertThat(stored.getTicketReference()).matches("TKT-[0-9A-F]{8}");
        assertThat(stored.getMessages()).singleElement().satisfies(m -> {
            assertThat(m.getSender()).isEqualTo(MessageSender.REQUESTER);
            assertThat(m.getMessageText()).isEqualTo("Driver was rude");
            assertThat(m.getSenderName()).isEqualTo("Asha");
            assertThat(m.getId()).isNotBlank();
            assertThat(m.isInternal()).isFalse();
        });
    }

    @Test
    void driverTicketsAreMarkedAsDriverAndBlankRideIdIsDropped() {
        HelpdeskTicketResponse created = service.create(RAVI,
                new HelpdeskTicketCreateRequest("Payout", "PAYMENT", "Missing payout", " "));
        assertThat(created.rideId()).isNull();
        assertThat(repo.rows.get(created.id()).getRequesterType()).isEqualTo(RequesterType.DRIVER);
        assertThat(repo.rows.get(created.id()).getRaisedByType()).isEqualTo("DRIVER");
    }

    @Test
    void listShowsOnlyOwnTicketsOfTheSessionOrganizationNewestFirst() {
        HelpdeskTicketResponse first = open(ASHA, "first");
        HelpdeskTicketResponse second = open(ASHA, "second");
        open(RAVI, "someone else");
        open(ASHA_OTHER_ORG, "same user, other organization");

        HelpdeskTicketPage page = service.list(ASHA, 0, 20);

        assertThat(page.total()).isEqualTo(2);
        assertThat(page.items()).extracting(HelpdeskTicketResponse::id).containsExactly(second.id(), first.id());
        assertThat(page.page()).isZero();
        assertThat(page.size()).isEqualTo(20);
        assertThat(service.list(ASHA_OTHER_ORG, 0, 20).total()).isEqualTo(1);
    }

    @Test
    void pageSizeIsCappedAtFiftyAndNonsenseValuesAreClamped() {
        for (int i = 0; i < 55; i++) {
            open(ASHA, "t" + i);
        }
        HelpdeskTicketPage capped = service.list(ASHA, 0, 500);
        assertThat(capped.size()).isEqualTo(50);
        assertThat(capped.items()).hasSize(50);
        assertThat(capped.total()).isEqualTo(55);

        assertThat(service.list(ASHA, 1, 50).items()).hasSize(5);

        HelpdeskTicketPage clamped = service.list(ASHA, -3, 0);
        assertThat(clamped.page()).isZero();
        assertThat(clamped.size()).isEqualTo(1);
    }

    @Test
    void someoneElsesTicketOrOneOfAnotherOrganizationIs404() {
        HelpdeskTicketResponse mine = open(ASHA, "mine");

        assertThat(service.get(ASHA, mine.id()).id()).isEqualTo(mine.id());
        for (HelpdeskRequester stranger : List.of(RAVI, ASHA_OTHER_ORG)) {
            assertNotFound(() -> service.get(stranger, mine.id()));
            assertNotFound(() -> service.messages(stranger, mine.id()));
            assertNotFound(() -> service.reply(stranger, mine.id(), "hi"));
        }
        assertNotFound(() -> service.get(ASHA, "missing"));
        assertThat(repo.rows.get(mine.id()).getMessages()).hasSize(1);
    }

    @Test
    void staffTicketsWithoutRequesterAreNeverVisible() {
        SupportTicket staff = new SupportTicket();
        staff.setTenantId("org-a");
        staff.setRaisedById("cust-1");
        repo.save(staff);
        assertNotFound(() -> service.get(ASHA, staff.getId()));
        assertThat(service.list(ASHA, 0, 20).total()).isZero();
    }

    @Test
    void messagesHideInternalNotesAndClearTheUnreadMark() {
        HelpdeskTicketResponse t = open(ASHA, "help");
        SupportTicket stored = repo.rows.get(t.id());
        TicketMessage note = new TicketMessage();
        note.setSenderType("ADMIN");
        note.setMessageText("customer called twice, check fraud");
        note.setInternal(true);
        TicketMessage reply = new TicketMessage();
        reply.setSenderType("ADMIN");
        reply.setMessageText("We are on it");
        stored.getMessages().add(note);
        stored.getMessages().add(reply);
        stored.setUnreadForRequester(true);

        List<HelpdeskMessageResponse> thread = service.messages(ASHA, t.id());

        assertThat(thread).extracting(HelpdeskMessageResponse::body).containsExactly("Driver was rude", "We are on it");
        assertThat(thread).extracting(HelpdeskMessageResponse::sender).containsExactly("REQUESTER", "SUPPORT");
        assertThat(thread.get(1).senderName()).isEqualTo("Support");
        assertThat(thread.get(1).id()).isEqualTo(t.id() + "-2");
        assertThat(repo.rows.get(t.id()).isUnreadForRequester()).isFalse();

        int saves = repo.saves;
        service.messages(ASHA, t.id());
        assertThat(repo.saves).as("no write when nothing was unread").isEqualTo(saves);
    }

    @Test
    void replyAddsARequesterMessageAndHandsTheTicketBackToSupport() {
        HelpdeskTicketResponse t = open(ASHA, "help");
        SupportTicket stored = repo.rows.get(t.id());
        stored.setStatus(SupportTicketStatus.RESOLVED);
        stored.setUnreadForStaff(false);

        HelpdeskMessageResponse msg = service.reply(ASHA, t.id(), "  still broken ");

        assertThat(msg.sender()).isEqualTo("REQUESTER");
        assertThat(msg.body()).isEqualTo("still broken");
        assertThat(msg.senderName()).isEqualTo("Asha");
        assertThat(msg.createdAt()).isEqualTo(clock.now);
        assertThat(stored.getStatus()).isEqualTo(SupportTicketStatus.OPEN);
        assertThat(stored.isUnreadForStaff()).isTrue();
        assertThat(stored.getLastMessageAt()).isEqualTo(clock.now);
        assertThat(stored.getMessages()).hasSize(2);
    }

    @Test
    void replyToAResolvedAssignedTicketGoesBackInProgressAndOtherStatesStay() {
        HelpdeskTicketResponse t = open(ASHA, "help");
        SupportTicket stored = repo.rows.get(t.id());
        stored.setStatus(SupportTicketStatus.RESOLVED);
        stored.setAssignedTo("agent-1");
        service.reply(ASHA, t.id(), "again");
        assertThat(stored.getStatus()).isEqualTo(SupportTicketStatus.IN_PROGRESS);

        stored.setStatus(SupportTicketStatus.ESCALATED);
        stored.setMessages(null);
        service.reply(ASHA, t.id(), "and again");
        assertThat(stored.getStatus()).isEqualTo(SupportTicketStatus.ESCALATED);
        assertThat(stored.getMessages()).hasSize(1);
    }

    @Test
    void replyToAClosedTicketIs409TicketClosed() {
        HelpdeskTicketResponse t = open(ASHA, "help");
        repo.rows.get(t.id()).setStatus(SupportTicketStatus.CLOSED);

        assertThatThrownBy(() -> service.reply(ASHA, t.id(), "hello?"))
                .isInstanceOfSatisfying(riderException.class, e -> {
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getErrorCode()).isEqualTo("TICKET_CLOSED");
                });
        assertThat(repo.rows.get(t.id()).getMessages()).hasSize(1);
    }

    private static void assertNotFound(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
