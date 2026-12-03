package com.rider.admin.notification.controller;

import com.rider.admin.notification.dto.BroadcastSendRequest;
import com.rider.admin.notification.service.NotificationProxyService;
import com.rider.admin.shared.dto.ResponseObject;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationProxyService notificationProxyService;

    @GetMapping
    public ResponseEntity<ResponseObject> list(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(ResponseObject.success(notificationProxyService.list(page, size)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResponseObject> byId(@PathVariable String id) {
        return ResponseEntity.ok(ResponseObject.success(notificationProxyService.byId(id)));
    }

    @PostMapping("/send")
    public ResponseEntity<ResponseObject> send(@RequestBody BroadcastSendRequest body) {
        return ResponseEntity.ok(ResponseObject.success(notificationProxyService.send(body)));
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<ResponseObject> cancel(@PathVariable String id) {
        notificationProxyService.cancel(id);
        return ResponseEntity.ok(ResponseObject.success(null));
    }

    @GetMapping("/templates")
    public ResponseEntity<ResponseObject> listTemplates() {
        return ResponseEntity.ok(ResponseObject.success(notificationProxyService.listTemplates()));
    }

    @PostMapping("/templates")
    public ResponseEntity<ResponseObject> createTemplate(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ResponseObject.success(notificationProxyService.createTemplate(body)));
    }
}
