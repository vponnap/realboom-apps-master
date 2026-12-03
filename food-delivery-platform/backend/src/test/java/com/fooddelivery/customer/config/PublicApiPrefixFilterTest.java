package com.fooddelivery.customer.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class PublicApiPrefixFilterTest {
  private final PublicApiPrefixFilter filter = new PublicApiPrefixFilter("/api/v1/food");

  private HttpServletRequest seenBy(String uri, String query) throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
    request.setServletPath(uri);
    request.setQueryString(query);
    request.setServerName("ops.example");
    MockFilterChain chain = new MockFilterChain();
    filter.doFilter(request, new MockHttpServletResponse(), chain);
    return (HttpServletRequest) chain.getRequest();
  }

  @Test
  void servesAFeatureUnderThePrefixAsItsPlainApiPath() throws Exception {
    HttpServletRequest seen = seenBy("/api/v1/food/admin/customers", "page=2&size=10");

    assertThat(seen.getRequestURI()).isEqualTo("/api/v1/admin/customers");
    assertThat(seen.getServletPath()).isEqualTo("/api/v1/admin/customers");
    assertThat(seen.getPathInfo()).isNull();
    assertThat(seen.getQueryString()).isEqualTo("page=2&size=10");
    assertThat(seen.getRequestURL().toString())
        .isEqualTo("http://ops.example/api/v1/admin/customers");
  }

  @Test
  void keepsUploadsAndActuatorAtTheRoot() throws Exception {
    assertThat(seenBy("/api/v1/food/uploads/profiles/a.png", null).getRequestURI())
        .isEqualTo("/uploads/profiles/a.png");
    assertThat(seenBy("/api/v1/food/actuator/health", null).getRequestURI())
        .isEqualTo("/actuator/health");
  }

  @Test
  void leavesPlainPathsAndOtherPathsAlone() throws Exception {
    HttpServletRequest plain = seenBy("/api/v1/admin/customers", null);
    assertThat(plain.getRequestURI()).isEqualTo("/api/v1/admin/customers");
    assertThat(seenBy("/api/v1/foodie/x", null).getRequestURI()).isEqualTo("/api/v1/foodie/x");
    assertThat(seenBy("/api/v1/food", null).getRequestURI()).isEqualTo("/api/v1/food");
    assertThat(seenBy("/uploads/profiles/a.png", null).getRequestURI())
        .isEqualTo("/uploads/profiles/a.png");
  }

  @Test
  void aTrailingSlashOnTheConfiguredPrefixIsIgnored() throws Exception {
    PublicApiPrefixFilter other = new PublicApiPrefixFilter("/api/v1/food/");
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/food/auth/login");
    MockFilterChain chain = new MockFilterChain();

    other.doFilter(request, new MockHttpServletResponse(), chain);

    assertThat(((HttpServletRequest) chain.getRequest()).getRequestURI())
        .isEqualTo("/api/v1/auth/login");
  }

  @Test
  void anEmptyPrefixTurnsTheAliasOff() throws Exception {
    PublicApiPrefixFilter off = new PublicApiPrefixFilter("");
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/food/admin/x");
    MockFilterChain chain = new MockFilterChain();

    off.doFilter(request, new MockHttpServletResponse(), chain);

    assertThat(((HttpServletRequest) chain.getRequest()).getRequestURI())
        .isEqualTo("/api/v1/food/admin/x");
  }
}
