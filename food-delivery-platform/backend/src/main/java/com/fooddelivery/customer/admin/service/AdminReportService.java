package com.fooddelivery.customer.admin.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.customer.admin.model.Refund;
import com.fooddelivery.customer.coupon.model.CouponUsage;
import com.fooddelivery.customer.customer.model.Customer;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.payment.model.Payment;
import com.fooddelivery.customer.restaurant.model.Restaurant;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.stereotype.Service;

@Service
public class AdminReportService {
  private static final Map<String, Class<?>> TYPES =
      Map.of(
          "orders",
          Order.class,
          "payments",
          Payment.class,
          "customers",
          Customer.class,
          "restaurants",
          Restaurant.class,
          "refunds",
          Refund.class,
          "coupon-usages",
          CouponUsage.class);
  private final MongoTemplate mongo;
  private final ObjectMapper mapper;

  public AdminReportService(MongoTemplate mongo, ObjectMapper mapper) {
    this.mongo = mongo;
    this.mapper = mapper;
  }

  public List<Map<String, Object>> data(String report, Map<String, String> filters, int limit) {
    Class<?> type = TYPES.get(report);
    if (type == null) throw new IllegalArgumentException("Unsupported report");
    Query query =
        query(filters)
            .with(Sort.by(Sort.Direction.DESC, "createdAt"))
            .limit(Math.min(Math.max(limit, 1), 5000));
    return mongo.find(query, type).stream().map(this::map).toList();
  }

  public void csv(String report, Map<String, String> filters, OutputStream output)
      throws IOException {
    Class<?> type = TYPES.get(report);
    if (type == null) throw new IllegalArgumentException("Unsupported report");
    Writer writer = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
    boolean[] header = {false};
    try (java.util.stream.Stream<?> stream =
        mongo.stream(query(filters).with(Sort.by(Sort.Direction.DESC, "createdAt")), type)) {
      stream.forEach(
          value -> {
            try {
              Map<String, Object> row = map(value);
              if (!header[0]) {
                writer.write(String.join(",", row.keySet()));
                writer.write("\n");
                header[0] = true;
              }
              writer.write(
                  row.values().stream().map(this::cell).reduce((a, b) -> a + "," + b).orElse(""));
              writer.write("\n");
            } catch (IOException exception) {
              throw new UncheckedIOException(exception);
            }
          });
    }
    writer.flush();
  }

  private Query query(Map<String, String> filters) {
    Query query = new Query();
    add(query, "restaurantId", filters.get("restaurantId"));
    add(query, "customerId", filters.get("customerId"));
    add(query, "orderStatus", filters.get("orderStatus"));
    add(query, "paymentStatus", filters.get("paymentStatus"));
    String start = filters.get("startDate"), end = filters.get("endDate");
    if ((start != null && !start.isBlank()) || (end != null && !end.isBlank())) {
      Criteria c = Criteria.where("createdAt");
      if (start != null && !start.isBlank()) c = c.gte(Instant.parse(start));
      if (end != null && !end.isBlank()) c = c.lte(Instant.parse(end));
      query.addCriteria(c);
    }
    return query;
  }

  private void add(Query query, String field, String value) {
    if (value != null && !value.isBlank()) query.addCriteria(Criteria.where(field).is(value));
  }

  private Map<String, Object> map(Object value) {
    Map<String, Object> result = mapper.convertValue(value, new TypeReference<>() {});
    result.remove("password");
    return result;
  }

  private String cell(Object value) {
    String text = value == null ? "" : String.valueOf(value);
    return "\"" + text.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ") + "\"";
  }
}
