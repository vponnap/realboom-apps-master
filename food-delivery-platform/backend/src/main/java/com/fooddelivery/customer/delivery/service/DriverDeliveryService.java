package com.fooddelivery.customer.delivery.service;

import com.fooddelivery.customer.admin.model.DeliveryPartner;
import com.fooddelivery.customer.delivery.model.DeliveryAssignment;
import com.fooddelivery.customer.delivery.model.DeliveryTracking;
import com.fooddelivery.customer.delivery.repository.*;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.order.repository.OrderRepository;
import com.fooddelivery.customer.order.service.OrderStatusPublisher;
import com.fooddelivery.customer.sales.application.FoodSalesJournalService;
import com.fooddelivery.customer.security.CurrentDriver;
import java.time.Instant;
import java.util.*;
import org.springframework.data.mongodb.core.*;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class DriverDeliveryService {
  private static final Set<DeliveryAssignment.Status> ACTIVE =
      EnumSet.of(
          DeliveryAssignment.Status.ASSIGNED,
          DeliveryAssignment.Status.ACCEPTED,
          DeliveryAssignment.Status.ARRIVED_AT_RESTAURANT,
          DeliveryAssignment.Status.PICKED_UP,
          DeliveryAssignment.Status.ON_THE_WAY,
          DeliveryAssignment.Status.ARRIVED_AT_CUSTOMER);
  private final DeliveryAssignmentRepository assignments;
  private final DeliveryPartnerRepository drivers;
  private final DeliveryTrackingRepository tracking;
  private final OrderRepository orders;
  private final MongoTemplate mongo;
  private final CurrentDriver current;
  private final DriverRealtimeService realtime;
  private final OrderStatusPublisher publisher;
  private final FoodSalesJournalService salesJournal;

  public DriverDeliveryService(
      DeliveryAssignmentRepository a,
      DeliveryPartnerRepository d,
      DeliveryTrackingRepository t,
      OrderRepository o,
      MongoTemplate m,
      CurrentDriver c,
      DriverRealtimeService r,
      OrderStatusPublisher p,
      FoodSalesJournalService salesJournal) {
    assignments = a;
    drivers = d;
    tracking = t;
    orders = o;
    mongo = m;
    current = c;
    realtime = r;
    publisher = p;
    this.salesJournal = salesJournal;
  }

  public DeliveryPartner profile() {
    return drivers.findById(current.id()).orElseThrow(this::notFound);
  }

  public DeliveryPartner status(String value) {
    if (!Set.of("AVAILABLE", "OFFLINE").contains(value)) throw invalid("INVALID_DRIVER_STATUS");
    DeliveryPartner d = profile();
    if ("AVAILABLE".equals(value) && current().isPresent())
      throw new BusinessException(
          "DRIVER_BUSY", "Complete the active delivery first", HttpStatus.CONFLICT);
    d.setAvailability(value);
    drivers.save(d);
    realtime.availability(d.getDeliveryPartnerId(), value);
    return d;
  }

  public List<DeliveryAssignment> available() {
    String id = current.id();
    List<DeliveryAssignment> values =
        new ArrayList<>(
            assignments.findByStatusAndDriverIdIsNull(DeliveryAssignment.Status.ASSIGNED));
    values.addAll(assignments.findByStatusAndDriverId(DeliveryAssignment.Status.ASSIGNED, id));
    return values;
  }

  public Optional<DeliveryAssignment> current() {
    return assignments.findFirstByDriverIdAndStatusIn(current.id(), ACTIVE);
  }

  public List<DeliveryAssignment> history() {
    return assignments.findByDriverIdOrderByAssignedAtDesc(current.id());
  }

  public DeliveryAssignment accept(String id) {
    String driverId = current.id();
    Query q =
        Query.query(
            new Criteria()
                .andOperator(
                    Criteria.where("_id").is(id),
                    Criteria.where("status").is(DeliveryAssignment.Status.ASSIGNED),
                    new Criteria()
                        .orOperator(
                            Criteria.where("driverId").is(null),
                            Criteria.where("driverId").is(driverId))));
    Update u =
        new Update()
            .set("driverId", driverId)
            .set("status", DeliveryAssignment.Status.ACCEPTED)
            .set("acceptedAt", Instant.now());
    DeliveryAssignment a =
        mongo.findAndModify(
            q, u, FindAndModifyOptions.options().returnNew(true), DeliveryAssignment.class);
    if (a == null)
      throw new BusinessException(
          "DELIVERY_ALREADY_ASSIGNED",
          "This delivery has already been accepted",
          HttpStatus.CONFLICT);
    DeliveryPartner d = profile();
    d.setAvailability("BUSY");
    d.setCurrentOrderId(a.getOrderId());
    drivers.save(d);
    realtime.availability(driverId, "BUSY");
    return a;
  }

  public DeliveryAssignment reject(String id) {
    return transition(id, DeliveryAssignment.Status.ASSIGNED, DeliveryAssignment.Status.REJECTED);
  }

  public DeliveryAssignment transition(
      String id, DeliveryAssignment.Status from, DeliveryAssignment.Status to) {
    DeliveryAssignment a = owned(id);
    if (a.getStatus() != from) throw invalid("INVALID_DELIVERY_STATUS");
    a.setStatus(to);
    Instant now = Instant.now();
    switch (to) {
      case ARRIVED_AT_RESTAURANT -> a.setReachedRestaurantAt(now);
      case PICKED_UP -> a.setPickedUpAt(now);
      case ARRIVED_AT_CUSTOMER -> a.setReachedCustomerAt(now);
      case DELIVERED -> a.setDeliveredAt(now);
      case CANCELLED, REJECTED -> a.setCancelledAt(now);
      default -> {}
    }
    DeliveryAssignment saved = assignments.save(a);
    syncTracking(saved);
    mapOrder(saved);
    realtime.lifecycle(saved.getOrderId(), saved.getStatus().name());
    if (to == DeliveryAssignment.Status.DELIVERED
        || to == DeliveryAssignment.Status.CANCELLED
        || to == DeliveryAssignment.Status.REJECTED) release();
    return saved;
  }

  public DeliveryAssignment complete(String id, boolean cashCollected) {
    DeliveryAssignment assignment = owned(id);
    if ("CASH_ON_DELIVERY".equals(assignment.getPaymentType()) && !cashCollected) {
      throw new BusinessException(
          "COD_NOT_CONFIRMED", "Confirm cash collection before completion", HttpStatus.CONFLICT);
    }
    if (cashCollected) {
      assignment.setCashCollected(true);
      assignment.setCashCollectedAt(Instant.now());
      assignments.save(assignment);
    }
    return transition(
        id, DeliveryAssignment.Status.ARRIVED_AT_CUSTOMER, DeliveryAssignment.Status.DELIVERED);
  }

  public DeliveryAssignment owned(String id) {
    DeliveryAssignment a = assignments.findById(id).orElseThrow(this::notFound);
    if (!current.id().equals(a.getDriverId())) throw notFound();
    return a;
  }

  public void location(DriverRealtimeService.Location l) {
    DeliveryAssignment a = current().orElse(null);
    realtime.location(current.id(), a == null ? null : a.getOrderId(), l);
    if (a != null) {
      tracking
          .findByOrderId(a.getOrderId())
          .ifPresent(
              value -> {
                value.setLatitude(l.latitude());
                value.setLongitude(l.longitude());
                tracking.save(value);
              });
    }
  }

  private void syncTracking(DeliveryAssignment assignment) {
    tracking
        .findByOrderId(assignment.getOrderId())
        .ifPresent(
            value -> {
              DeliveryTracking.DeliveryState state =
                  switch (assignment.getStatus()) {
                    case ASSIGNED, ACCEPTED -> DeliveryTracking.DeliveryState.ASSIGNED;
                    case ARRIVED_AT_RESTAURANT -> DeliveryTracking.DeliveryState.AT_RESTAURANT;
                    case PICKED_UP -> DeliveryTracking.DeliveryState.PICKED_UP;
                    case ON_THE_WAY, ARRIVED_AT_CUSTOMER ->
                        DeliveryTracking.DeliveryState.OUT_FOR_DELIVERY;
                    case DELIVERED -> DeliveryTracking.DeliveryState.DELIVERED;
                    default -> value.getState();
                  };
              value.setState(state);
              tracking.save(value);
            });
  }

  private void mapOrder(DeliveryAssignment a) {
    Order.OrderStatus s =
        switch (a.getStatus()) {
          case PICKED_UP -> Order.OrderStatus.PICKED_UP;
          case ON_THE_WAY -> Order.OrderStatus.OUT_FOR_DELIVERY;
          case DELIVERED -> Order.OrderStatus.DELIVERED;
          default -> null;
        };
    if (s != null) {
      Order o = orders.findById(a.getOrderId()).orElseThrow(this::notFound);
      if (s == Order.OrderStatus.DELIVERED) {
        // Outbox first: a crash after this leaves a sale that waits for delivery, never a lost one.
        salesJournal.recordDelivery(o.getOrderId());
      }
      o.setOrderStatus(s);
      orders.save(o);
      publisher.publish(o);
    }
  }

  private void release() {
    DeliveryPartner d = profile();
    d.setCurrentOrderId(null);
    d.setAvailability("AVAILABLE");
    drivers.save(d);
    realtime.availability(d.getDeliveryPartnerId(), "AVAILABLE");
  }

  private BusinessException notFound() {
    return new BusinessException("DELIVERY_NOT_FOUND", "Delivery not found", HttpStatus.NOT_FOUND);
  }

  private BusinessException invalid(String code) {
    return new BusinessException(code, "Invalid delivery state transition", HttpStatus.CONFLICT);
  }
}
