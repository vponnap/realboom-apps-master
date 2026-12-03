package com.railcab.train.admin.booking;

import com.railcab.train.admin.UserDirectory;
import com.railcab.train.admin.booking.dto.AdminCancelBookingRequest;
import com.railcab.train.admin.booking.dto.AdminCancellationChargesRequest;
import com.railcab.train.admin.booking.dto.AdminFileTdrRequest;
import com.railcab.train.booking.repository.TrainBookingAdminFilter;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.cancellation.TrainCancellationUseCase;
import com.railcab.train.cancellation.TrainCancellationUseCase.LifecycleOutput;
import com.railcab.train.cancellation.dto.FileTdrRequest;
import com.railcab.train.common.CommonRequestMapper;
import com.railcab.train.common.CommonRequestObject;
import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.common.RequestValidationException;
import com.railcab.train.common.TrainException;
import com.railcab.train.ticket.TicketServiceUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Admin cancel / fee preview / TDR / ticket: controller envelope handling, service delegation, list filter mapping. */
class AdminBookingActionTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final TrainCancellationUseCase cancellations = mock(TrainCancellationUseCase.class);
    private final TicketServiceUseCase tickets = mock(TicketServiceUseCase.class);
    private final AdminBookingActionService service = new AdminBookingActionService(cancellations, tickets);
    private final AdminBookingActionController controller = new AdminBookingActionController(service,
            new CommonRequestMapper(JSON, Validation.buildDefaultValidatorFactory().getValidator()));

    @BeforeEach
    void admin() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("adm-1", null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static CommonRequestObject envelope(Map<String, Object> payload) {
        CommonRequestObject o = new CommonRequestObject();
        o.setRequestObject(payload);
        return o;
    }

    @Test
    void cancelTakesTheAdminFromTheTokenAndPassesTheTrimmedReason() {
        when(cancellations.adminCancel(any())).thenReturn(new LifecycleOutput(true, "Booking cancelled successfully",
                Map.of("bookingId", 5L)));

        ResponseEntity<CommonResponseObject> res = controller.cancel(5L,
                envelope(Map.of("psgnToken", "YNNNNN", "reason", "  customer called  ", "adminId", "forged")));

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().getMessage()).isEqualTo("Booking cancelled successfully");
        ArgumentCaptor<TrainCancellationUseCase.AdminCancelInput> in = ArgumentCaptor.forClass(TrainCancellationUseCase.AdminCancelInput.class);
        verify(cancellations).adminCancel(in.capture());
        assertThat(in.getValue().adminId()).isEqualTo("adm-1");
        assertThat(in.getValue().bookingId()).isEqualTo(5L);
        assertThat(in.getValue().reason()).isEqualTo("customer called");
    }

    @Test
    void anUnconfirmedCancelAnswers202WithTheSameEnvelope() {
        when(cancellations.adminCancel(any())).thenReturn(new LifecycleOutput(false, "confirming with IRCTC",
                Map.of("status", "PENDING_VERIFICATION")));
        ResponseEntity<CommonResponseObject> res = controller.cancel(5L, envelope(Map.of("psgnToken", "YNNNNN", "reason", "r")));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(res.getBody().getResponseObject()).isEqualTo(Map.of("status", "PENDING_VERIFICATION"));
    }

    @Test
    void cancelRequiresAReasonAndAValidToken() {
        assertThatThrownBy(() -> controller.cancel(5L, envelope(Map.of("psgnToken", "YNNNNN"))))
                .isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> controller.cancel(5L, envelope(Map.of("psgnToken", "YNNNNN", "reason", "  "))))
                .isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> controller.cancel(5L, envelope(Map.of("psgnToken", "YY", "reason", "r"))))
                .isInstanceOf(RequestValidationException.class);
        assertThatThrownBy(() -> controller.cancel(5L, envelope(Map.of("psgnToken", "YNNNNN", "reason", "x".repeat(501)))))
                .isInstanceOf(RequestValidationException.class);
        verifyNoInteractions(cancellations);
    }

    @Test
    void cancelWithoutAnAuthenticatedAdminIs401() {
        SecurityContextHolder.clearContext();
        assertThatThrownBy(() -> controller.cancel(5L, envelope(Map.of("psgnToken", "YNNNNN", "reason", "r"))))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
        verifyNoInteractions(cancellations);
    }

    @Test
    void feePreviewIsReadOnlyAndAlways200() {
        when(cancellations.adminCancellationCharges(any())).thenReturn(new LifecycleOutput(true,
                "Cancellation charges calculated", Map.of("mode", "irctc")));
        ResponseEntity<CommonResponseObject> res = controller.cancellationCharges(5L, envelope(Map.of("psgnToken", "YNNNNN")));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(cancellations).adminCancellationCharges(new TrainCancellationUseCase.AdminChargesInput(5L, "YNNNNN"));
        verify(cancellations, never()).adminCancel(any());
    }

    @Test
    void fileTdrForwardsEveryTdrFieldPlusAdminAndReason() {
        when(cancellations.adminFileTdr(any())).thenReturn(new LifecycleOutput(true, "TDR filed successfully", Map.of()));
        controller.fileTdr(5L, envelope(Map.of("psgnToken", "YNNNNN", "rsnIndex", "3", "remarks", "no show", "reason", "train cancelled")));

        ArgumentCaptor<TrainCancellationUseCase.AdminTdrInput> in = ArgumentCaptor.forClass(TrainCancellationUseCase.AdminTdrInput.class);
        verify(cancellations).adminFileTdr(in.capture());
        assertThat(in.getValue().adminId()).isEqualTo("adm-1");
        assertThat(in.getValue().reason()).isEqualTo("train cancelled");
        assertThat(in.getValue().request()).isEqualTo(new FileTdrRequest("YNNNNN", "3", null, null, null, null, "no show"));

        assertThatThrownBy(() -> controller.fileTdr(5L, envelope(Map.of("psgnToken", "YNNNNN", "rsnIndex", "3"))))
                .isInstanceOf(RequestValidationException.class);
    }

    @Test
    void ticketPdfIsServedInlineUncachedWithoutAnOwnerCheck() {
        when(tickets.renderPdfForAdmin(7L)).thenReturn(new TicketServiceUseCase.PdfOutput(new byte[] {'%', 'P', 'D', 'F'}, "12 34/5"));

        ResponseEntity<byte[]> res = controller.ticketPdf(7L);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).hasSize(4);
        assertThat(res.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains("inline").contains("ERS_12345.pdf");
        assertThat(res.getHeaders().getCacheControl()).contains("no-store");
        verify(tickets, never()).renderPdf(any());
    }

    @Test
    void ticketPdfOfAnUnknownBookingPropagates404() {
        when(tickets.renderPdfForAdmin(9L)).thenThrow(TrainException.notFound("Booking not found"));
        assertThatThrownBy(() -> controller.ticketPdf(9L))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    // ---- list filters (G5) ----

    private final AdminBookingService listService = new AdminBookingService(mock(TrainBookingRepository.class),
            new AdminBookingMapper(JSON), mock(UserDirectory.class));

    @Test
    void listFilterMapsPaymentLabelsAndClass() {
        TrainBookingAdminFilter paid = listService.filter("All", null, null, null, " 3a ", "paid");
        assertThat(paid.travelClass()).isEqualTo("3a");
        assertThat(paid.includePaymentStatuses()).containsExactly("PAID");
        assertThat(paid.excludePaymentStatuses()).isNull();

        TrainBookingAdminFilter pending = listService.filter(null, null, null, null, null, "Pending");
        assertThat(pending.travelClass()).isNull();
        assertThat(pending.includePaymentStatuses()).isNull();
        assertThat(pending.excludePaymentStatuses()).containsExactlyInAnyOrder("PAID", "FAILED", "REFUNDED");

        assertThat(listService.filter(null, null, null, null, "All", "All").travelClass()).isNull();
        assertThat(listService.filter(null, null, null, null, "", "").includePaymentStatuses()).isNull();
        assertThat(listService.filter(null, null, null, null, null, "Refunded").includePaymentStatuses())
                .containsExactly("REFUNDED");
        assertThat(listService.filter(null, null, null, null, null, "failed").includePaymentStatuses())
                .containsExactly("FAILED");
    }

    @Test
    void listFilterRejectsAnUnknownPaymentStatus() {
        assertThatThrownBy(() -> listService.filter(null, null, null, null, null, "Bogus"))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void requestRecordsAreWhatTheDocsSay() {
        assertThat(new AdminCancelBookingRequest("YNNNNN", "r").psgnToken()).isEqualTo("YNNNNN");
        assertThat(new AdminCancellationChargesRequest("YNNNNN").psgnToken()).isEqualTo("YNNNNN");
        assertThat(new AdminFileTdrRequest("YNNNNN", "3", null, null, null, null, null, "why").reason()).isEqualTo("why");
    }
}
