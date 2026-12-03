package com.railcab.franchise.adapter.out.persistence;

import com.railcab.franchise.search.*;
import com.railcab.franchise.support.PostgresTestDatabase;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import java.util.*;
import java.util.function.BiConsumer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class FranchiseSearchOutboxOnPostgresTest {
 PostgresTestDatabase db;FranchiseSearchSource source;SearchEventPublisher publisher;FranchiseSearchIndexService index;
 @BeforeEach void setup(){
  db=PostgresTestDatabase.fresh();db.jdbc().update("delete from franchise_search_work",Map.of());
  source=mock(FranchiseSearchSource.class);publisher=mock(SearchEventPublisher.class);
  index=new FranchiseSearchIndexService(db.jdbc(),new DataSourceTransactionManager(db.dataSource()),source,publisher,true);
 }
 @Test void changesAreCommittedWithTheBusinessWriteAndDoNotEscapeRollback(){
  var store=new JdbcFranchiseStore(db.jdbc(),PostgresTestDatabase.CLOCK);
  db.transaction().executeWithoutResult(status->{store.insert("org-a","f1","RBM-1","owner");status.setRollbackOnly();});
  assertThat(db.jdbc().queryForObject("select count(*) from franchise_search_work where tenant_id='org-a'",Map.of(),Long.class)).isZero();
  store.insert("org-a","f1","RBM-1","owner");
  assertThat(db.jdbc().queryForList("select model from franchise_search_work where tenant_id='org-a'",Map.of(),String.class))
   .contains("FRANCHISE_FRANCHISE","FRANCHISE_MINE","FRANCHISE_EVENT_TYPE");
 }
 @Test void publishedRecordsAndDeletionUseTheSharedStreamContract(){
  records("p1","p2");index.reindex("org-a","FRANCHISE_PLAN");index.publishPending();
  verify(publisher).index(eq("FRANCHISE_PLAN"),eq("org-a:p1"),anyMap());
  verify(publisher).index(eq("FRANCHISE_PLAN"),eq("org-a:p2"),anyMap());
  records("p1");index.reindex("org-a","FRANCHISE_PLAN");index.publishPending();
  verify(publisher).delete("FRANCHISE_PLAN","org-a:p2");
  assertThat(index.status("org-a")).containsEntry("state","COMPLETED").containsEntry("publishedRecords",1L);
 }
 @Test void aBrokerFailureKeepsTheWorkAndCannotDeleteExistingRecords(){
  records("p1");doThrow(new IllegalStateException("broker unavailable")).when(publisher).index(anyString(),anyString(),anyMap());
  index.reindex("org-a","FRANCHISE_PLAN");index.publishPending();
  assertThat(index.status("org-a")).containsEntry("pending",1L).containsEntry("retrying",1L);
  verify(publisher,never()).delete(anyString(),anyString());
 }
 @Test void aWriteDuringPublishingRetainsAnotherPass(){
  doAnswer(call->{index.reindex("org-a","FRANCHISE_PLAN");return null;}).when(source).scan(eq("FRANCHISE_PLAN"),eq("org-a"),any());
  index.reindex("org-a","FRANCHISE_PLAN");index.publishPending();
  assertThat(index.status("org-a")).containsEntry("pending",1L);
 }
 @SuppressWarnings("unchecked") private void records(String... keys){
  doAnswer(call->{
   BiConsumer<String,Map<String,Object>> emit=call.getArgument(2);
   for(String key:keys)emit.accept("org-a:"+key,Map.of("ownerKey","org-a","tenantId","org-a","text1","APP","payload",Map.of("id",key)));
   return null;
  }).when(source).scan(eq("FRANCHISE_PLAN"),eq("org-a"),any());
 }
}
