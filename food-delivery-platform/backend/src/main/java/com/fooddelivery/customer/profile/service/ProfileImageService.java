package com.fooddelivery.customer.profile.service;

import com.fooddelivery.customer.exception.BusinessException;
import java.io.IOException;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProfileImageService {
  private static final Set<String> ALLOWED = Set.of("image/jpeg", "image/png", "image/webp");
  private final MongoTemplate mongo;
  private final String publicBaseUrl;

  public ProfileImageService(
      MongoTemplate mongo,
      @Value("${app.upload.public-base-url}") String publicOrigin,
      @Value("${app.api.public-prefix:/api/v1/food}") String publicPrefix) {
    this.mongo = mongo;
    // Origin of the site plus the prefix the API is published under, e.g.
    // https://ops.example/api/v1/food
    this.publicBaseUrl = publicOrigin.replaceAll("/+$", "") + publicPrefix.replaceAll("/+$", "");
  }

  public String store(MultipartFile image) {
    if (image.isEmpty() || !ALLOWED.contains(image.getContentType()))
      throw new BusinessException(
          "INVALID_IMAGE", "Upload a JPEG, PNG, or WebP image", HttpStatus.BAD_REQUEST);
    if (image.getSize() > 5 * 1024 * 1024)
      throw new BusinessException(
          "IMAGE_TOO_LARGE", "Profile image must be at most 5 MB", HttpStatus.BAD_REQUEST);
    String id = UUID.randomUUID().toString();
    try {
      byte[] bytes = image.getBytes();
      if (!matches(bytes, image.getContentType()))
        throw new BusinessException(
            "INVALID_IMAGE", "Image content does not match its type", HttpStatus.BAD_REQUEST);
      mongo.insert(
          new Document("_id", id)
              .append("contentType", image.getContentType())
              .append("base64", Base64.getEncoder().encodeToString(bytes))
              .append("createdAt", new java.util.Date()),
          "media_images");
      return publicBaseUrl + "/media/images/" + id;
    } catch (IOException exception) {
      throw new BusinessException(
          "IMAGE_UPLOAD_FAILED", "Unable to store profile image", HttpStatus.INTERNAL_SERVER_ERROR);
    }
  }

  public Document find(String id) {
    Document image = mongo.findById(id, Document.class, "media_images");
    if (image == null)
      throw new BusinessException("IMAGE_NOT_FOUND", "Image not found", HttpStatus.NOT_FOUND);
    return image;
  }

  private static boolean matches(byte[] b, String type) {
    if (b.length < 12) return false;
    return switch (type) {
      case "image/png" ->
          b[0] == (byte) 0x89
              && b[1] == 80
              && b[2] == 78
              && b[3] == 71
              && b[4] == 13
              && b[5] == 10
              && b[6] == 26
              && b[7] == 10;
      case "image/jpeg" -> b[0] == (byte) 0xff && b[1] == (byte) 0xd8 && b[2] == (byte) 0xff;
      case "image/webp" ->
          b[0] == 82
              && b[1] == 73
              && b[2] == 70
              && b[3] == 70
              && b[8] == 87
              && b[9] == 69
              && b[10] == 66
              && b[11] == 80;
      default -> false;
    };
  }
}
