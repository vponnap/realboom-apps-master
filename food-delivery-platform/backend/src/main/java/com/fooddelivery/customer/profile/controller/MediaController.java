package com.fooddelivery.customer.profile.controller;

import com.fooddelivery.customer.profile.service.ProfileImageService;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/media/images")
public class MediaController {
  private final ProfileImageService images;

  public MediaController(ProfileImageService images) {
    this.images = images;
  }

  @GetMapping("/{id}")
  public ResponseEntity<byte[]> image(@PathVariable String id) {
    Document image = images.find(id);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(image.getString("contentType")))
        .cacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePublic().immutable())
        .header("X-Content-Type-Options", "nosniff")
        .body(Base64.getDecoder().decode(image.getString("base64")));
  }
}
