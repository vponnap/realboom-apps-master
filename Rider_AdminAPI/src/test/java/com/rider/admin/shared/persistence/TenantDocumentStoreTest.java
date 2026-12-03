package com.rider.admin.shared.persistence;
import com.rider.admin.driver.model.Driver;
import com.rider.admin.shared.security.AuthContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.domain.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class TenantDocumentStoreTest {
 DocumentStore raw;TenantDocumentStore store;
 @BeforeEach void setup(){raw=mock(DocumentStore.class);store=new TenantDocumentStore(raw);caller("org-a");}
 @AfterEach void clear(){SecurityContextHolder.clearContext();}
 void caller(String tenant){var p=new AuthContext("staff","ADMIN",tenant,List.of("ADMIN"),null);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p,null,List.of()));}
 Driver driver(String id,String tenant){Driver d=new Driver();d.setId(id);d.setTenantId(tenant);return d;}
 @Test void creationUsesVerifiedOrganizationEvenWhenEntityOwnershipWasForged(){
  Driver d=driver(null,"org-b");store.save(d);assertThat(d.getTenantId()).isEqualTo("org-a");verify(raw).save(d);
 }
 @Test void tenantIdCannotBeChosenInAnApiBody() throws Exception {
  Driver d=new ObjectMapper().readValue("{\"tenantId\":\"org-b\",\"fullName\":\"Driver\"}",Driver.class);assertThat(d.getTenantId()).isNull();
 }
 @Test void foreignIdsCannotBeOverwrittenOrRead(){
  when(raw.findById(Driver.class,"foreign")).thenReturn(Optional.of(driver("foreign","org-b")));
  assertThat(store.findById(Driver.class,"foreign")).isEmpty();assertThatThrownBy(()->store.save(driver("foreign","org-a"))).isInstanceOf(AccessDeniedException.class);
  verify(raw,never()).save(any());
 }
 @Test void legacyDocumentsBelongOnlyToDefault(){
  when(raw.findById(Driver.class,"old")).thenReturn(Optional.of(driver("old",null)));
  assertThat(store.findById(Driver.class,"old")).isEmpty();caller("default");assertThat(store.findById(Driver.class,"old")).isPresent();
  Driver old=driver("old","org-b");store.save(old);assertThat(old.getTenantId()).isEqualTo("default");
 }
 @Test void ownershipIsAppliedBeforePagingCountsAndWritesWithoutChangingTheOriginalQuery(){
  DocQuery original=DocQuery.where("status","ACTIVE");Pageable page=PageRequest.of(2,20);
  store.page(Driver.class,original,page);store.count(Driver.class,original);store.update(Driver.class,original,Map.of("fullName","Changed"));store.delete(Driver.class,original);
  ArgumentCaptor<DocQuery> q=ArgumentCaptor.forClass(DocQuery.class);verify(raw).page(eq(Driver.class),q.capture(),eq(page));
  verify(raw).count(eq(Driver.class),q.capture());verify(raw).update(eq(Driver.class),q.capture(),anyMap());verify(raw).delete(eq(Driver.class),q.capture());
  assertThat(original.clauses()).hasSize(1);for(DocQuery scoped:q.getAllValues())assertThat(scoped.clauses()).anyMatch(c->"tenantId".equals(c.field())&&"org-a".equals(c.value()));
 }
 @Test void updatesCannotTransferOwnership(){assertThatThrownBy(()->store.update(Driver.class,DocQuery.all(),Map.of("tenantId","org-b"))).isInstanceOf(AccessDeniedException.class);}
 @Test void aUserWithoutOrganizationCannotCreateOrListOwnedData(){caller(null);assertThatThrownBy(()->store.save(driver(null,null))).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->store.count(Driver.class,DocQuery.all())).isInstanceOf(AccessDeniedException.class);}
 @Test void backgroundWorkPreservesExplicitOwnership(){SecurityContextHolder.clearContext();Driver d=driver(null,"org-b");store.save(d);assertThat(d.getTenantId()).isEqualTo("org-b");}
 @Test void springSelectsTheGuardAsThePrimaryStore(){
  new ApplicationContextRunner().withBean(MongoDocumentStore.class,()->mock(MongoDocumentStore.class)).withUserConfiguration(TenantDocumentStore.class)
   .run(ctx->{assertThat(ctx).hasNotFailed();assertThat(ctx.getBean(DocumentStore.class)).isInstanceOf(TenantDocumentStore.class);});
 }
}

