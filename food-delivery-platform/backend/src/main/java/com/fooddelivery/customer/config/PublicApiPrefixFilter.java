package com.fooddelivery.customer.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Serves the API under its public prefix ({@code app.api.public-prefix}, {@code /api/v1/food} by
 * default) so a reverse proxy or the staff portal can reach it as {@code
 * <prefix>/<feature>/<function>} without rewriting anything: {@code /api/v1/food/admin/customers}
 * is handled as {@code /api/v1/admin/customers}, and {@code /api/v1/food/uploads/...} and {@code
 * /api/v1/food/actuator/...} as {@code /uploads/...} and {@code /actuator/...}. The plain paths
 * keep working, so existing clients and the payment webhook address do not change.
 *
 * <p>The rewrite happens before Spring Security, so every rule (public paths, the admin role, rate
 * limits) sees the plain path.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PublicApiPrefixFilter extends OncePerRequestFilter {
  private static final String API_ROOT = "/api/v1";
  private static final String[] ROOT_LEVEL_AREAS = {"/uploads/", "/actuator/"};

  private final String prefix;

  public PublicApiPrefixFilter(@Value("${app.api.public-prefix:/api/v1/food}") String prefix) {
    this.prefix = prefix.replaceAll("/+$", "");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String path = request.getRequestURI();
    if (!prefix.isEmpty() && path.startsWith(prefix + "/")) {
      chain.doFilter(
          new RewrittenRequest(request, plainPath(path.substring(prefix.length()))), response);
      return;
    }
    chain.doFilter(request, response);
  }

  /**
   * {@code remainder} starts with "/": an upload or actuator path stays at the root, everything
   * else is under /api/v1.
   */
  private static String plainPath(String remainder) {
    for (String area : ROOT_LEVEL_AREAS) {
      if (remainder.startsWith(area)) {
        return remainder;
      }
    }
    return API_ROOT + remainder;
  }

  /**
   * The same request, seen at the plain path (the query string, headers and body are untouched).
   */
  private static final class RewrittenRequest extends HttpServletRequestWrapper {
    private final String path;

    RewrittenRequest(HttpServletRequest request, String path) {
      super(request);
      this.path = path;
    }

    @Override
    public String getRequestURI() {
      return path;
    }

    @Override
    public StringBuffer getRequestURL() {
      StringBuffer url = new StringBuffer(super.getRequestURL());
      int start = url.indexOf("://") + 3;
      int pathStart = url.indexOf("/", start);
      return pathStart < 0 ? url.append(path) : url.replace(pathStart, url.length(), path);
    }

    @Override
    public String getServletPath() {
      return path;
    }

    @Override
    public String getPathInfo() {
      return null;
    }
  }
}
