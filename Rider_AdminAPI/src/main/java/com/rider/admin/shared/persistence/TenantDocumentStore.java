package com.rider.admin.shared.persistence;
import com.rider.admin.shared.security.TenantAccess;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import java.util.*;
/** Tenant guard shared by Mongo and PostgreSQL. Raw delegates are used only for ownership validation. */
@Component
@Primary
public class TenantDocumentStore implements DocumentStore {
 private final DocumentStore delegate;
 @org.springframework.beans.factory.annotation.Autowired
 public TenantDocumentStore(ObjectProvider<MongoDocumentStore> mongo,ObjectProvider<JsonDocumentStore> postgres) {
  DocumentStore sql=postgres.getIfAvailable();this.delegate=sql!=null?sql:Objects.requireNonNull(mongo.getIfAvailable());
 }
 TenantDocumentStore(DocumentStore delegate){this.delegate=delegate;}
 private DocQuery scoped(Class<?> type,DocQuery query) {
  if(!TenantOwned.class.isAssignableFrom(type))return query;
  String tenant=TenantAccess.currentTenantFilter();
  if(tenant!=null&&tenant.isBlank())throw new AccessDeniedException("An organization is required");
  return TenantAccess.filter(query.copy(),tenant);
 }
 private static String owner(TenantOwned doc){return doc.getTenantId()==null||doc.getTenantId().isBlank()?TenantAccess.DEFAULT_TENANT_ID:doc.getTenantId();}
 @Override public <T> T save(T entity) {
  if(entity instanceof TenantOwned doc) {
   String tenant=TenantAccess.currentTenantFilter();
   if(tenant!=null&&tenant.isBlank())throw new AccessDeniedException("An organization is required");
   Optional<T> existing=doc.getId()==null?Optional.empty():delegate.findById((Class<T>)entity.getClass(),doc.getId());
   if(existing.isPresent()){
    String stored=owner((TenantOwned)existing.get());
    if(tenant!=null&&!tenant.equals(stored))throw new AccessDeniedException("Document belongs to another organization");
    doc.setTenantId(stored);
   }else{
    // A signed caller cannot choose ownership, including a forged tenantId in a body or stale in-memory model.
    doc.setTenantId(tenant==null?owner(doc):tenant);
   }
  }
  return delegate.save(entity);
 }
 @Override public <T> Optional<T> findById(Class<T> type,String id) {
  Optional<T> result=delegate.findById(type,id);
  if(!TenantOwned.class.isAssignableFrom(type))return result;
  String tenant=TenantAccess.currentTenantFilter();
  if(tenant!=null&&tenant.isBlank())return Optional.empty();
  return result.filter(row->TenantAccess.allows(tenant,((TenantOwned)row).getTenantId()));
 }
 @Override public <T> List<T> find(Class<T> type,DocQuery query,Sort sort,int limit,long offset){return delegate.find(type,scoped(type,query),sort,limit,offset);}
 @Override public <T> Page<T> page(Class<T> type,DocQuery query,Pageable page){return delegate.page(type,scoped(type,query),page);}
 @Override public long count(Class<?> type,DocQuery query){return delegate.count(type,scoped(type,query));}
 @Override public long update(Class<?> type,DocQuery query,Map<String,Object> fields){
  if(TenantOwned.class.isAssignableFrom(type)&&fields.keySet().stream().anyMatch(k->k.equals("tenantId")||k.startsWith("tenantId.")))
   throw new AccessDeniedException("Document organization cannot be changed");
  return delegate.update(type,scoped(type,query),fields);
 }
 @Override public long delete(Class<?> type,DocQuery query){return delegate.delete(type,scoped(type,query));}
 @Override public void deleteById(Class<?> type,String id){
  if(TenantOwned.class.isAssignableFrom(type))delegate.delete(type,scoped(type,DocQuery.where("id",id)));
  else delegate.deleteById(type,id);
 }
 @Override public List<Map.Entry<String,Long>> countBy(Class<?> type,String field,DocQuery query,int limit){return delegate.countBy(type,field,scoped(type,query),limit);}
}

