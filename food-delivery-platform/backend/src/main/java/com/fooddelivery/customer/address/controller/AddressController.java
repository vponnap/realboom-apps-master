package com.fooddelivery.customer.address.controller;

import com.fooddelivery.customer.address.model.Address;
import com.fooddelivery.customer.address.repository.AddressRepository;
import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.security.CurrentCustomer;
import java.util.List;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/addresses")
public class AddressController {
  private final AddressRepository repo;
  private final CurrentCustomer current;

  public AddressController(AddressRepository r, CurrentCustomer c) {
    repo = r;
    current = c;
  }

  @GetMapping
  ApiResponse<List<AddressView>> all() {
    return ApiResponse.success(
        "Addresses loaded",
        repo.findByCustomerId(current.id()).stream().map(AddressView::of).toList());
  }

  @GetMapping("/{id}")
  ApiResponse<AddressView> one(@PathVariable String id) {
    return ApiResponse.success("Address loaded", AddressView.of(find(id)));
  }

  @PostMapping
  ResponseEntity<ApiResponse<AddressView>> create(@RequestBody AddressRequest r) {
    Address a = map(new Address(), r);
    a.setCustomerId(current.id());
    if (repo.findByCustomerId(current.id()).isEmpty()) a.setDefault(true);
    return ResponseEntity.status(201)
        .body(ApiResponse.success("Address created", AddressView.of(repo.save(a))));
  }

  @PutMapping("/{id}")
  ApiResponse<AddressView> update(@PathVariable String id, @RequestBody AddressRequest r) {
    Address a = find(id);
    boolean d = a.isDefault();
    map(a, r);
    a.setDefault(d);
    return ApiResponse.success("Address updated", AddressView.of(repo.save(a)));
  }

  @DeleteMapping("/{id}")
  ApiResponse<Void> delete(@PathVariable String id) {
    repo.delete(find(id));
    return ApiResponse.success("Address deleted", null);
  }

  @PutMapping("/{id}/default")
  ApiResponse<AddressView> setDefault(@PathVariable String id) {
    Address chosen = find(id);
    List<Address> all = repo.findByCustomerId(current.id());
    all.forEach(a -> a.setDefault(a.getAddressId().equals(chosen.getAddressId())));
    repo.saveAll(all);
    chosen.setDefault(true);
    return ApiResponse.success("Default address updated", AddressView.of(chosen));
  }

  private Address find(String id) {
    return repo.findByAddressIdAndCustomerId(id, current.id())
        .orElseThrow(
            () ->
                new BusinessException(
                    "ADDRESS_NOT_FOUND", "Address not found", HttpStatus.NOT_FOUND));
  }

  private Address map(Address a, AddressRequest r) {
    a.setAddressType(r.addressType());
    a.setHouseNumber(r.houseNumber());
    a.setBuilding(r.building());
    a.setStreet(r.street());
    a.setLandmark(r.landmark());
    a.setArea(r.area());
    a.setCity(r.city());
    a.setState(r.state());
    a.setCountry(r.country());
    a.setPostalCode(r.postalCode());
    a.setLatitude(r.latitude());
    a.setLongitude(r.longitude());
    return a;
  }

  public record AddressRequest(
      Address.AddressType addressType,
      String houseNumber,
      String building,
      String street,
      String landmark,
      String area,
      String city,
      String state,
      String country,
      String postalCode,
      double latitude,
      double longitude) {}

  public record AddressView(
      String addressId,
      Address.AddressType addressType,
      String houseNumber,
      String building,
      String street,
      String landmark,
      String area,
      String city,
      String state,
      String country,
      String postalCode,
      double latitude,
      double longitude,
      boolean isDefault) {
    static AddressView of(Address a) {
      return new AddressView(
          a.getAddressId(),
          a.getAddressType(),
          a.getHouseNumber(),
          a.getBuilding(),
          a.getStreet(),
          a.getLandmark(),
          a.getArea(),
          a.getCity(),
          a.getState(),
          a.getCountry(),
          a.getPostalCode(),
          a.getLatitude(),
          a.getLongitude(),
          a.isDefault());
    }
  }
}
