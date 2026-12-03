package com.railcab.franchise.adapter.in.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.location.LocationStore;
import com.railcab.franchise.search.FranchiseSearchModels;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;

/** Indexes the same public DTOs as the CRUD APIs, with no passwords, KYC documents or bank records. */
@Component
public class FranchiseSearchSource implements com.railcab.franchise.search.FranchiseSearchSource {
 private final FranchiseController franchises;
 private final MoneyRuleController rules;
 private final LocationController places;
 private final PackageTemplateController packages;
 private final EventTypeController events;
 private final DriverSubscriptionPlanController subscriptionPlans;
 private final DriverSubscriptionAdminController subscriptions;
 private final MemberController members;
 private final DriverController drivers;
 private final LedgerController ledger;
 private final PayoutController payouts;
 private final SaleReconciliationController reconciliations;
 private final FranchiseStore store;
 private final LocationStore locationStore;
 private final NamedParameterJdbcTemplate jdbc;
 private final ObjectMapper json;
 public FranchiseSearchSource(FranchiseController franchises,MoneyRuleController rules,LocationController places,
   PackageTemplateController packages,EventTypeController events,DriverSubscriptionPlanController subscriptionPlans,
   DriverSubscriptionAdminController subscriptions,MemberController members,DriverController drivers,LedgerController ledger,
   PayoutController payouts,SaleReconciliationController reconciliations,FranchiseStore store,LocationStore locationStore,
   NamedParameterJdbcTemplate jdbc,ObjectMapper json){
  this.franchises=franchises;this.rules=rules;this.places=places;this.packages=packages;this.events=events;
  this.subscriptionPlans=subscriptionPlans;this.subscriptions=subscriptions;this.members=members;this.drivers=drivers;
  this.ledger=ledger;this.payouts=payouts;this.reconciliations=reconciliations;this.store=store;
  this.locationStore=locationStore;this.jdbc=jdbc;this.json=json.copy()
   .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
   .enable(com.fasterxml.jackson.databind.DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
 }
 @Override public void scan(String model,String tenant,BiConsumer<String,Map<String,Object>> consumer){
  var previous=SecurityContextHolder.getContext();
  var context=SecurityContextHolder.createEmptyContext();
  var caller=new UsernamePasswordAuthenticationToken("franchise-search-indexer",null,List.of());
  caller.setDetails(new CallerDetails(tenant,false));context.setAuthentication(caller);SecurityContextHolder.setContext(context);
  try{
   switch(model){
    case "FRANCHISE_FRANCHISE","FRANCHISE_MINE" -> pages(model,tenant,p->p==0?franchises.listAll():CommonResponseObject.success(List.of()),null,consumer);
    case "FRANCHISE_PLAN" -> pages(model,tenant,p->franchises.plans(null,null,null,null,null,null,null,p,100),null,consumer);
    case "FRANCHISE_FEE_SCHEDULE" -> pages(model,tenant,p->rules.listFees(null,null,null,null,null,p,100),null,consumer);
    case "FRANCHISE_COMMISSION_PLAN" -> pages(model,tenant,p->rules.listPlans(null,null,null,null,null,p,100),null,consumer);
    case "FRANCHISE_REFERRAL_PLAN" -> pages(model,tenant,p->rules.listReferrals(null,null,null,null,null,p,100),null,consumer);
    case "FRANCHISE_PAYOUT_RULE" -> pages(model,tenant,p->rules.listPayoutRules(null,null,null,null,null,p,100),null,consumer);
    case "FRANCHISE_LOCATION","FRANCHISE_LOCATION_CHILD","FRANCHISE_PLACE_OPTION","FRANCHISE_PLACE_OPTION_CHILD" ->
     pages(model,tenant,p->places.list(null,null,null,null,null,false,null,p,100),null,consumer);
    case "FRANCHISE_PACKAGE_TEMPLATE" -> pages(model,tenant,p->packages.list(null,null,null,p,100),null,consumer);
    case "FRANCHISE_EVENT_TYPE" -> pages(model,tenant,p->p==0?events.list(null,false):CommonResponseObject.success(List.of()),null,consumer);
    case "FRANCHISE_DRIVER_SUBSCRIPTION_PLAN" -> pages(model,tenant,p->p==0?subscriptionPlans.list(null,true):CommonResponseObject.success(List.of()),null,consumer);
    case "FRANCHISE_DRIVER_SUBSCRIPTION" -> pages(model,tenant,p->subscriptions.list(null,null,null,p,100),null,consumer);
    case "FRANCHISE_DRIVER_SUBSCRIPTION_CHARGE" -> {
     for(String id:jdbc.queryForList("select id from driver_subscription where tenant_id=:tenant order by id",Map.of("tenant",tenant),String.class))
      pages(model,tenant,p->subscriptions.charges(id,p,100),id,consumer);
    }
    case "FRANCHISE_LEDGER_ENTRY" -> pages(model,tenant,p->ledger.entries(null,null,null,null,null,null,p,100),null,consumer);
    case "FRANCHISE_PAYOUT" -> pages(model,tenant,p->payouts.list(null,null,null,p,100),null,consumer);
    case "FRANCHISE_SALE_RECONCILIATION" -> pages(model,tenant,p->reconciliations.runs(p,100),null,consumer);
    case "FRANCHISE_AGENT","FRANCHISE_ADMIN_MEMBER","FRANCHISE_MEMBER","FRANCHISE_ADMIN_DRIVER","FRANCHISE_DRIVER" -> {
     for(String id:jdbc.queryForList("select id from franchise where tenant_id=:tenant order by id",Map.of("tenant",tenant),String.class)) {
      if(model.equals("FRANCHISE_AGENT"))pages(model,tenant,p->CommonResponseObject.success(p==0?store.agents(tenant,id,1000000):List.of()),id,consumer);
      else if(model.endsWith("DRIVER"))pages(model,tenant,p->drivers.adminDrivers(id,p,100),id,consumer);
      else pages(model,tenant,p->members.adminMembers(id,null,p,100),id,consumer);
     }
    }
    default -> throw new IllegalArgumentException("Unknown franchise search source: "+model);
   }
  }finally{SecurityContextHolder.setContext(previous);}
 }
 private void pages(String model,String tenant,IntFunction<CommonResponseObject> read,String parent,BiConsumer<String,Map<String,Object>> consumer){
  for(int page=0;;page++){
   CommonResponseObject response=read.apply(page);
   if(!Boolean.TRUE.equals(response.getSuccess()))throw new IllegalStateException("Franchise index source failed: "+model);
   JsonNode root=json.valueToTree(response.getResponseObject()),rows=rows(root);long count=0;
   for(JsonNode row:rows){emit(model,tenant,(ObjectNode)row,parent,consumer);count++;}
   if(count==0||root.isArray()||page(root).path("totalElements").asLong(Long.MAX_VALUE)<=((long)page+1)*100)break;
  }
 }
 private JsonNode rows(JsonNode root){
  if(root.isArray())return root;
  for(String key:List.of("items","content","plans"))if(root.path(key).isArray())return root.path(key);
  if(root.has("members"))return rows(root.path("members"));
  throw new IllegalStateException("Unsupported franchise source page");
 }
 private JsonNode page(JsonNode root){return root.has("members")?root.path("members"):root;}
 private void emit(String model,String tenant,ObjectNode row,String parent,BiConsumer<String,Map<String,Object>> consumer){
  String id=null;for(String key:List.of("id","unitId","employeeId","memberId","code","runId"))if(row.hasNonNull(key)){id=row.path(key).asText();break;}
  if(id==null||id.isBlank())throw new IllegalStateException("Franchise source row has no identity: "+model);
  if(parent!=null)row.put(model.endsWith("CHARGE")?"subscriptionId":"franchiseId",parent);
  if(row.has("unitId"))row.put("franchiseId",row.path("unitId").asText());
  if(!row.hasNonNull("franchiseId")&&row.path("scope").hasNonNull("franchiseId"))row.set("franchiseId",row.path("scope").path("franchiseId"));
  if(model.contains("LOCATION")||model.contains("PLACE_OPTION")){
   row.put("usable",locationStore.usable(id));
   if(row.path("parent").hasNonNull("id"))row.put("parentId",row.path("parent").path("id").asText());
  }
  if(model.equals("FRANCHISE_PLAN"))for(JsonNode place:row.path("chain")){
   if(place.path("type").asText().equals("STATE"))row.put("stateId",place.path("id").asText());
   if(place.path("type").asText().equals("DISTRICT"))row.put("districtId",place.path("id").asText());
  }
  Map<String,Object> fields=new java.util.LinkedHashMap<>();
  var spec=FranchiseSearchModels.require(model);
  if(!spec.global()){fields.put("ownerKey",tenant);fields.put("tenantId",tenant);}
  for(var slot:spec.slots().entrySet()){
   JsonNode value=row;for(String part:slot.getValue().split("\\."))value=value.path(part);
   if(value.isMissingNode()||value.isNull())continue;
   if(slot.getKey().startsWith("text"))fields.put(slot.getKey(),value.isValueNode()?value.asText():value.toString());
   else if(slot.getKey().startsWith("date")&&!slot.getKey().startsWith("datetime"))fields.put(slot.getKey(),value.asText().substring(0,10)+"T00:00:00Z");
   else fields.put(slot.getKey(),json.convertValue(value,Object.class));
  }
  StringBuilder searchText=new StringBuilder();
  for(String key:List.of("name","fullName","code","applicationCode","countryName","stateName","districtName","city","planName","email","phone"))
   searchText.append(row.path(key).asText("")).append(' ');
  for(JsonNode place:row.path("chain"))searchText.append(place.path("name").asText()).append(' ');
  fields.put("text13",searchText.toString().toLowerCase(java.util.Locale.ROOT));
  if(row.hasNonNull("createdAt"))fields.put("createdAt",row.path("createdAt").asText());
  fields.put("payload",json.convertValue(row,Map.class));
  consumer.accept(spec.global()?id:tenant+":"+id,fields);
 }
}
