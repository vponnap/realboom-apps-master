package com.rider.admin.vendor.controller;

import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.vendor.service.VendorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/vendors")
@RequiredArgsConstructor
public class PublicVendorController {

    private final VendorService vendorService;

    @PostMapping("/register")
    public ResponseEntity<ResponseObject> register(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(ResponseObject.success(vendorService.registerPublicVendor(body)));
    }

}
