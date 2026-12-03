package com.fooddelivery.customer.profile.controller;

import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.customer.model.Customer;
import com.fooddelivery.customer.customer.repository.CustomerRepository;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.profile.service.ProfileImageService;
import com.fooddelivery.customer.security.CurrentCustomer;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/profile")
public class ProfileController {
  private final CustomerRepository customers;
  private final CurrentCustomer current;
  private final PasswordEncoder encoder;
  private final ProfileImageService images;

  public ProfileController(
      CustomerRepository c, CurrentCustomer u, PasswordEncoder e, ProfileImageService images) {
    customers = c;
    current = u;
    encoder = e;
    this.images = images;
  }

  @PostMapping(
      value = "/image",
      consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
  ApiResponse<ProfileView> image(
      @RequestPart("image") org.springframework.web.multipart.MultipartFile image) {
    Customer customer = customer();
    customer.setProfileImage(images.store(image));
    return ApiResponse.success("Profile image updated", view(customers.save(customer)));
  }

  @GetMapping
  ApiResponse<ProfileView> get() {
    return ApiResponse.success("Profile loaded", view(customer()));
  }

  @PutMapping
  ApiResponse<ProfileView> update(@RequestBody UpdateProfile r) {
    Customer c = customer();
    c.setFirstName(r.firstName());
    c.setLastName(r.lastName());
    c.setDateOfBirth(r.dateOfBirth());
    c.setGender(r.gender());
    c.setProfileImage(r.profileImage());
    return ApiResponse.success("Profile updated", view(customers.save(c)));
  }

  @PutMapping("/password")
  ApiResponse<Void> password(@RequestBody PasswordChange r) {
    Customer c = customer();
    if (!encoder.matches(r.currentPassword(), c.getPassword()))
      throw new BusinessException(
          "INVALID_PASSWORD", "Current password is incorrect", HttpStatus.BAD_REQUEST);
    c.setPassword(encoder.encode(r.newPassword()));
    customers.save(c);
    return ApiResponse.success("Password updated", null);
  }

  private Customer customer() {
    return customers.findById(current.id()).orElseThrow();
  }

  private ProfileView view(Customer c) {
    return new ProfileView(
        c.getCustomerId(),
        c.getFirstName(),
        c.getLastName(),
        c.getEmail(),
        c.getMobile(),
        c.getProfileImage(),
        c.getDateOfBirth(),
        c.getGender(),
        c.isEmailVerified(),
        c.isMobileVerified());
  }

  public record UpdateProfile(
      String firstName,
      String lastName,
      java.time.LocalDate dateOfBirth,
      String gender,
      String profileImage) {}

  public record PasswordChange(String currentPassword, String newPassword) {}

  public record ProfileView(
      String customerId,
      String firstName,
      String lastName,
      String email,
      String mobile,
      String profileImage,
      java.time.LocalDate dateOfBirth,
      String gender,
      boolean emailVerified,
      boolean mobileVerified) {}
}
