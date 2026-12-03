package com.railcab.franchise.adapter.in.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.FranchiseModels.*;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.location.LocationStore;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import java.math.BigDecimal;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class FranchiseSearchSourceTest {
 @Test void plansPublishThePublicMoneyDtoAndTheSameEavFieldsAsTheWebBinding(){
  var controller=mock(FranchiseController.class);
  var plan=new FranchisePlan("p1","MATRIMONY","IN","India","AP","Andhra","Nuzvid",5,new BigDecimal("1000.50"),"INR");
  when(controller.plans(isNull(),isNull(),isNull(),isNull(),isNull(),isNull(),isNull(),eq(0),eq(100)))
   .thenReturn(CommonResponseObject.success(MoneyResponses.plans(new FranchisePlans("INR",List.of(plan)))));
  var source=new FranchiseSearchSource(controller,mock(MoneyRuleController.class),mock(LocationController.class),
   mock(PackageTemplateController.class),mock(EventTypeController.class),mock(DriverSubscriptionPlanController.class),
   mock(DriverSubscriptionAdminController.class),mock(MemberController.class),mock(DriverController.class),mock(LedgerController.class),
   mock(PayoutController.class),mock(SaleReconciliationController.class),mock(FranchiseStore.class),mock(LocationStore.class),
   mock(NamedParameterJdbcTemplate.class),new ObjectMapper().findAndRegisterModules());
  var previous=SecurityContextHolder.getContext();Map<String,Map<String,Object>> emitted=new HashMap<>();
  source.scan("FRANCHISE_PLAN","org-a",emitted::put);
  assertThat(SecurityContextHolder.getContext()).isSameAs(previous);
  var fields=emitted.get("org-a:p1");assertThat(fields).containsEntry("ownerKey","org-a").containsEntry("tenantId","org-a").containsEntry("text1","MATRIMONY");
  assertThat(fields.get("text13").toString()).contains("nuzvid");
  var payload=(Map<?,?>)fields.get("payload");var fee=(Map<?,?>)payload.get("fee");
  assertThat(fee.get("code")).isEqualTo("INR");assertThat(new BigDecimal(fee.get("value").toString())).isEqualByComparingTo("1000.50");
  assertThat(payload.containsKey("chain")).isTrue();
 }
}
