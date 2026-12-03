package com.railcab.franchise.adapter.in.web;

import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.search.FranchiseSearchIndexService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Tenant-scoped administration of source records in the shared SearchAPI index. */
@RestController
@RequestMapping(WebConstants.BASE+"/search/reindex")
public class SearchReindexController {
 private final FranchiseSearchIndexService index;
 public SearchReindexController(FranchiseSearchIndexService index){this.index=index;}
 @PostMapping
 @Operation(summary="Reindex franchise records",description="Queues every franchise search model, or one model, for the session organization. The shared locations reference is indexed globally.")
 public ResponseEntity<CommonResponseObject> start(@RequestParam(required=false) String model){
  index.reindex(CallerContext.tenant(),model);
  return ResponseEntity.accepted().body(CommonResponseObject.success(index.status(CallerContext.tenant())));
 }
 @GetMapping
 @Operation(summary="Franchise search indexing progress")
 public CommonResponseObject status(){return CommonResponseObject.success(index.status(CallerContext.tenant()));}
}
