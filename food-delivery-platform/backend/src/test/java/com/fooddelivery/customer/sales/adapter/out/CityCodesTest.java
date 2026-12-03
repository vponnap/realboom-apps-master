package com.fooddelivery.customer.sales.adapter.out;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CityCodesTest {

  @Test
  void explicitCodeWins() {
    assertThat(CityCodes.of("hyd", "Hyderabad")).isEqualTo("HYD");
  }

  @Test
  void nameIsNormalised() {
    assertThat(CityCodes.of(null, " New Delhi ")).isEqualTo("NEW_DELHI");
    assertThat(CityCodes.of("  ", "Thiruvananthapuram-Kochi Region"))
        .isEqualTo("THIRUVANANTHAPURAM_K")
        .hasSize(20);
  }

  @Test
  void nothingUsableIsNull() {
    assertThat(CityCodes.of(null, null)).isNull();
    assertThat(CityCodes.of("", " ")).isNull();
    assertThat(CityCodes.of(null, "--")).isNull();
  }
}
