package com.fooddelivery.customer.profile.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.profile.controller.MediaController;
import java.util.Base64;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.mock.web.MockMultipartFile;

class ProfileImageServiceTest {
  private final MongoTemplate mongo = mock(MongoTemplate.class);
  private final ProfileImageService service =
      new ProfileImageService(mongo, "http://localhost:8080/", "/api/v1/food");
  private final byte[] png =
      Base64.getDecoder()
          .decode(
              "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aOuoAAAAASUVORK5CYII=");

  @Test
  void uploadStoresBase64AndRetrievalPreservesImageBytesAndType() {
    String url = service.store(new MockMultipartFile("image", "meal.png", "image/png", png));
    var captured = ArgumentCaptor.forClass(Document.class);
    verify(mongo).insert(captured.capture(), eq("media_images"));
    Document saved = captured.getValue();
    assertArrayEquals(png, Base64.getDecoder().decode(saved.getString("base64")));
    assertEquals("http://localhost:8080/api/v1/food/media/images/" + saved.getString("_id"), url);
    when(mongo.findById(saved.getString("_id"), Document.class, "media_images")).thenReturn(saved);
    var response = new MediaController(service).image(saved.getString("_id"));
    assertArrayEquals(png, response.getBody());
    assertEquals("image/png", response.getHeaders().getContentType().toString());
  }

  @Test
  void rejectsSpoofedImageWithoutWritingMongo() {
    assertThrows(
        BusinessException.class,
        () ->
            service.store(
                new MockMultipartFile(
                    "image", "fake.png", "image/png", "<script>alert(1)</script>".getBytes())));
    verifyNoInteractions(mongo);
  }

  @Test
  void rejectsOversizeImageWithoutWritingMongo() {
    assertThrows(
        BusinessException.class,
        () ->
            service.store(
                new MockMultipartFile(
                    "image", "large.png", "image/png", new byte[5 * 1024 * 1024 + 1])));
    verifyNoInteractions(mongo);
  }

  @Test
  void missingImageReturnsDomainNotFound() {
    assertThrows(BusinessException.class, () -> service.find("missing"));
  }
}
