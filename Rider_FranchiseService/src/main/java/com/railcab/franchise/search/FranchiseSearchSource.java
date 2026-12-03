package com.railcab.franchise.search;

import java.util.Map;
import java.util.function.BiConsumer;

/** Enumerates current public list DTOs in bounded source pages; never reads the search index. */
public interface FranchiseSearchSource {
 void scan(String model,String tenantId,BiConsumer<String,Map<String,Object>> record);
}
