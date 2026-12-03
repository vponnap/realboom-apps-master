package com.railcab.franchise.search;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Source-owned slot contracts, shared with the web clients and SearchAPI by the generator. */
public final class FranchiseSearchModels {
 public record Model(String model, Map<String,String> slots, Map<String,String> filters, String path, boolean global, boolean owned) {}
 private static final List<Model> MODELS=load();
 private FranchiseSearchModels() {}
 private static List<Model> load(){
  try(var in=FranchiseSearchModels.class.getResourceAsStream("/franchise-search-models.json")){
   return List.copyOf(Arrays.asList(new ObjectMapper().readValue(in,Model[].class)));
  }catch(IOException e){throw new IllegalStateException("Cannot load franchise search models",e);}
 }
 public static List<Model> all(){return MODELS;}
 public static Model require(String name){
  String code=name.trim().toUpperCase(Locale.ROOT).replace('-','_');
  return MODELS.stream().filter(m->m.model().equals(code)).findFirst()
   .orElseThrow(()->com.railcab.franchise.domain.FranchiseException.invalid("Unknown franchise search model: "+name));
 }
}
