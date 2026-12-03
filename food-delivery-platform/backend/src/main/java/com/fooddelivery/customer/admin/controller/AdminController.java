package com.fooddelivery.customer.admin.controller;

import com.fooddelivery.customer.admin.service.AdminService;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Page;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
  private final AdminService service;
  private final com.fooddelivery.customer.admin.service.AdminAnalyticsService analytics;
  private final com.fooddelivery.customer.admin.service.AdminReportService reports;
  private final com.fooddelivery.customer.profile.service.ProfileImageService images;

  public AdminController(
      AdminService service,
      com.fooddelivery.customer.admin.service.AdminAnalyticsService analytics,
      com.fooddelivery.customer.admin.service.AdminReportService reports,
      com.fooddelivery.customer.profile.service.ProfileImageService images) {
    this.service = service;
    this.analytics = analytics;
    this.reports = reports;
    this.images = images;
  }

  @GetMapping("/dashboard")
  public Map<String, Object> dashboard() {
    return service.dashboard();
  }

  @GetMapping(
      "/{resource:restaurants|categories|foods|customers|admin-users|orders|payments|coupons|offers|refunds|reviews|delivery-partners|support-tickets|notifications|settings}")
  public Page<Map<String, Object>> list(
      @PathVariable String resource,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(required = false) String search,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "createdAt") String sort,
      @RequestParam(defaultValue = "desc") String direction,
      @RequestParam Map<String, String> filters) {
    return service.list(resource, page, size, search, status, sort, direction, filters);
  }

  @GetMapping(
      "/{resource:restaurants|categories|foods|customers|admin-users|orders|payments|coupons|offers|refunds|reviews|delivery-partners|support-tickets|notifications|settings}/{id}")
  public Map<String, Object> get(@PathVariable String resource, @PathVariable String id) {
    return service.get(resource, id);
  }

  @PostMapping(
      "/{resource:restaurants|categories|foods|coupons|offers|delivery-partners|support-tickets|settings}")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(
      @PathVariable String resource, @Valid @RequestBody Map<String, Object> body) {
    return service.save(resource, null, body);
  }

  @PutMapping(
      "/{resource:restaurants|categories|foods|customers|coupons|offers|delivery-partners|support-tickets|settings}/{id}")
  public Map<String, Object> update(
      @PathVariable String resource,
      @PathVariable String id,
      @Valid @RequestBody Map<String, Object> body) {
    return service.save(resource, id, body);
  }

  @DeleteMapping(
      "/{resource:restaurants|categories|foods|coupons|offers|reviews|delivery-partners|support-tickets|notifications|settings}/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable String resource, @PathVariable String id) {
    service.delete(resource, id);
  }

  @PatchMapping("/orders/{id}/status")
  public Map<String, Object> status(@PathVariable String id, @RequestBody StatusRequest request) {
    return service.updateOrderStatus(id, request.status());
  }

  @GetMapping("/audit-logs")
  public Page<Map<String, Object>> auditLogs(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return service.auditLogs(page, size);
  }

  @GetMapping("/analytics")
  public Map<String, Object> analytics(
      @RequestParam(required = false) Instant startDate,
      @RequestParam(required = false) Instant endDate) {
    return analytics.analytics(startDate, endDate);
  }

  @GetMapping("/reports/{report:orders|payments|customers|restaurants|refunds|coupon-usages}")
  public List<Map<String, Object>> reports(
      @PathVariable String report,
      @RequestParam Map<String, String> filters,
      @RequestParam(defaultValue = "500") int limit) {
    return reports.data(report, filters, limit);
  }

  @GetMapping(
      value = "/reports/{report:orders|payments|customers|restaurants|refunds|coupon-usages}/csv",
      produces = "text/csv")
  public ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody>
      csv(@PathVariable String report, @RequestParam Map<String, String> filters) {
    org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody body =
        output -> reports.csv(report, filters, output);
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + report + ".csv\"")
        .body(body);
  }

  @PostMapping("/payments/{paymentId}/refund")
  public Map<String, Object> refund(
      @PathVariable String paymentId, @RequestBody RefundRequest request) {
    return service.refund(paymentId, request.amount(), request.reason());
  }

  @PostMapping("/orders/{orderId}/assign-delivery")
  public Map<String, Object> assignDelivery(
      @PathVariable String orderId, @RequestBody AssignmentRequest request) {
    return service.assignDelivery(orderId, request.deliveryPartnerId());
  }

  @PostMapping("/notifications/send")
  public Map<String, Object> notify(@RequestBody NotificationRequest request) {
    return service.sendNotification(
        request.targetType(),
        request.customerIds(),
        request.city(),
        request.title(),
        request.message(),
        request.type(),
        request.referenceId());
  }

  @GetMapping("/profile")
  public Map<String, Object> profile() {
    return service.profile();
  }

  @PutMapping("/profile")
  public Map<String, Object> profile(@RequestBody Map<String, Object> request) {
    return service.updateProfile(request);
  }

  @PutMapping("/profile/password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void password(@RequestBody PasswordRequest request) {
    service.changePassword(request.currentPassword(), request.newPassword());
  }

  @PatchMapping(
      "/{resource:restaurants|categories|foods|customers|admin-users|delivery-partners}/{id}/status")
  public Map<String, Object> resourceStatus(
      @PathVariable String resource, @PathVariable String id, @RequestBody StatusRequest request) {
    return service.updateResourceStatus(resource, id, request.status());
  }

  @PatchMapping("/reviews/{id}/status")
  public Map<String, Object> reviewStatus(
      @PathVariable String id, @RequestBody StatusRequest request) {
    return service.moderateReview(id, request.status());
  }

  @PostMapping("/support-tickets/{id}/reply")
  public Map<String, Object> ticketReply(
      @PathVariable String id, @RequestBody TicketReplyRequest request) {
    return service.replyTicket(id, request.reply(), request.status(), request.priority());
  }

  @PostMapping(value = "/uploads/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String, String> image(
      @RequestPart("image") org.springframework.web.multipart.MultipartFile image) {
    return Map.of("url", images.store(image));
  }

  public record StatusRequest(String status) {}

  public record RefundRequest(java.math.BigDecimal amount, String reason) {}

  public record AssignmentRequest(String deliveryPartnerId) {}

  public record NotificationRequest(
      String targetType,
      List<String> customerIds,
      String city,
      String title,
      String message,
      String type,
      String referenceId) {}

  public record PasswordRequest(String currentPassword, String newPassword) {}

  public record TicketReplyRequest(String reply, String status, String priority) {}
}
