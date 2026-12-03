package com.railcab.franchise.search;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Durable, coalesced source changes publish ordinary UAM-compatible INDEX/DELETE events. */
@Service
public class FranchiseSearchIndexService {
 private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(FranchiseSearchIndexService.class);
 private final NamedParameterJdbcTemplate jdbc;
 private final TransactionTemplate transaction;
 private final FranchiseSearchSource source;
 private final SearchEventPublisher publisher;
 private final boolean enabled;
 record Work(String tenant,String model,long version,String lease){}
 public FranchiseSearchIndexService(NamedParameterJdbcTemplate jdbc,PlatformTransactionManager manager,
   FranchiseSearchSource source,SearchEventPublisher publisher,@Value("${railcab.search.indexing.enabled:true}") boolean enabled){
  this.jdbc=jdbc;this.transaction=new TransactionTemplate(manager);this.source=source;this.publisher=publisher;this.enabled=enabled;
 }
 public int reindex(String tenant,String model){
  var selected=model==null||model.isBlank()?FranchiseSearchModels.all():java.util.List.of(FranchiseSearchModels.require(model));
  jdbc.update("insert into franchise_search_tenant(tenant_id) values(:tenant) on conflict do nothing",Map.of("tenant",tenant));
  for(var spec:selected)jdbc.update("""
   insert into franchise_search_work(tenant_id,model) values(:tenant,:model)
   on conflict(tenant_id,model) do update set revision=franchise_search_work.revision+1
   """,Map.of("tenant",spec.global()?"*":tenant,"model",spec.model()));
  return selected.size();
 }
 public Map<String,Object> status(String tenant){
  var counts=jdbc.queryForMap("""
   select count(*) as pending, count(*) filter(where last_error is not null) as retrying
   from franchise_search_work where tenant_id in (:tenant,'*')
   """,Map.of("tenant",tenant));
  Map<String,Object> result=new LinkedHashMap<>(counts);
  result.put("state",((Number)counts.get("pending")).longValue()==0?"COMPLETED":"RUNNING");
  result.put("publishedRecords",jdbc.queryForObject("select count(*) from franchise_search_manifest where tenant_id in (:tenant,'*')",Map.of("tenant",tenant),Long.class));
  return result;
 }
 @Scheduled(fixedDelayString="${railcab.search.indexing.poll-ms:1000}")
 public void publishPending(){
  if(!enabled)return;
  Work work=transaction.execute(status->{
   var rows=jdbc.queryForList("""
    select tenant_id,model,revision from franchise_search_work
    where lease_until<current_timestamp order by enqueued_at,tenant_id,model for update skip locked limit 1
    """,Map.of());
   if(rows.isEmpty())return null;
   var row=rows.getFirst();String lease=UUID.randomUUID().toString();
   jdbc.update("update franchise_search_work set lease_token=:lease,lease_until=current_timestamp+interval '5 minutes' where tenant_id=:tenant and model=:model",
    Map.of("lease",lease,"tenant",row.get("tenant_id"),"model",row.get("model")));
   return new Work((String)row.get("tenant_id"),(String)row.get("model"),((Number)row.get("revision")).longValue(),lease);
  });
  if(work==null)return;
  String generation=UUID.randomUUID().toString();Map<String,Object> params=params(work);params.put("generation",generation);
  try{
   source.scan(work.model(),work.tenant(),(key,fields)->{
    renew(work);publisher.index(work.model(),key,fields);
    Map<String,Object> row=new LinkedHashMap<>(params);row.put("key",key);
    jdbc.update("""
     insert into franchise_search_manifest(tenant_id,model,model_key,generation) values(:tenant,:model,:key,:generation)
     on conflict(tenant_id,model,model_key) do update set generation=excluded.generation
     """,row);
   });
   for(String key:jdbc.queryForList("select model_key from franchise_search_manifest where tenant_id=:tenant and model=:model and generation<>:generation",params,String.class)){
    renew(work);publisher.delete(work.model(),key);Map<String,Object> row=new LinkedHashMap<>(params);row.put("key",key);
    jdbc.update("delete from franchise_search_manifest where tenant_id=:tenant and model=:model and model_key=:key and generation<>:generation",row);
   }
   jdbc.update("delete from franchise_search_work where tenant_id=:tenant and model=:model and revision=:revision and lease_token=:lease",params);
   jdbc.update("update franchise_search_work set lease_until=timestamp '1970-01-01',lease_token=null,last_error=null where tenant_id=:tenant and model=:model and lease_token=:lease",params);
  }catch(RuntimeException e){
   params.put("error",e.getClass().getSimpleName());
   jdbc.update("update franchise_search_work set lease_until=current_timestamp+interval '10 seconds',lease_token=null,last_error=:error where tenant_id=:tenant and model=:model and lease_token=:lease",params);
   LOG.warn("Franchise search publish will retry model={} tenant={} failure={}",work.model(),work.tenant(),e.getClass().getSimpleName());
  }
 }
 private void renew(Work work){
  if(jdbc.update("update franchise_search_work set lease_until=current_timestamp+interval '5 minutes' where tenant_id=:tenant and model=:model and lease_token=:lease and lease_until>current_timestamp",params(work))!=1)
   throw new IllegalStateException("Franchise indexing lease was lost");
 }
 private Map<String,Object> params(Work work){
  Map<String,Object> p=new LinkedHashMap<>();p.put("tenant",work.tenant());p.put("model",work.model());p.put("revision",work.version());p.put("lease",work.lease());return p;
 }
}
