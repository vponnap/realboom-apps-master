package com.fooddelivery.customer.address.model;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("addresses")
@CompoundIndex(name = "customer_default", def = "{'customerId':1,'isDefault':1}")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Address {
  @Id private String addressId;
  private String customerId;
  private AddressType addressType;
  private String houseNumber;
  private String building;
  private String street;
  private String landmark;
  private String area;
  private String city;
  private String state;
  private String country;
  private String postalCode;
  private double latitude;
  private double longitude;
  private boolean isDefault;

  public enum AddressType {
    HOME,
    WORK,
    OTHER
  }
}
