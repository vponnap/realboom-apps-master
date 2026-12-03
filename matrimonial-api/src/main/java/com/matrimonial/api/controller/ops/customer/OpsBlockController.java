package com.matrimonial.api.controller.ops.customer;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.OpsBlockResponse;
import com.matrimonial.api.service.ops.OpsBlockService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/ops/blocks")
@RequiredArgsConstructor
public class OpsBlockController {

    private final OpsBlockService opsBlockService;

    @GetMapping
    public ResponseEntity<Page<OpsBlockResponse>> list(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(opsBlockService.list(pageable));
    }
}
