package com.railcab.config.content.faq;

import com.railcab.config.common.CommonConstants;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.config.common.AdminPaging;
import com.railcab.config.common.CommonRequestMapper;
import com.railcab.config.common.CommonRequestObject;
import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.common.RequestObjectType;
import com.railcab.config.content.faq.FaqDtos.FaqRequest;
import com.railcab.config.security.CurrentUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Admin CRUD of FAQs. Changes are immediate. */
@RestController
@RequestMapping("/api/v1/config/faqs")
@Tag(name = "FAQs", description = "Frequently asked questions shown in the apps.")
public class FaqController {

    private final FaqService faqs;
    private final CommonRequestMapper requestMapper;

    public FaqController(FaqService faqs, CommonRequestMapper requestMapper) {
        this.faqs = faqs;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "List FAQs")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) String q,
                                                     @RequestParam(required = false) String audience,
                                                     @RequestParam(required = false) String cityCode,
                                                     @RequestParam(required = false) String language,
                                                     @RequestParam(required = false) Boolean active,
                                                     @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(CommonResponseObject.success(faqs.list(AdminPaging.text(q), AdminPaging.text(audience),
                cityCode, language, active, AdminPaging.index(page), AdminPaging.size(pageSize))));
    }

    @Operation(summary = "Get a FAQ")
    @GetMapping("/{id}")
    public ResponseEntity<CommonResponseObject> get(@PathVariable Long id) {
        return ResponseEntity.ok(CommonResponseObject.success(faqs.get(id)));
    }

    @Operation(summary = "Create a FAQ", description = "Request payload is a FaqRequest.")
    @RequestObjectType(FaqRequest.class)
    @PostMapping
    public ResponseEntity<CommonResponseObject> create(@Valid @RequestBody CommonRequestObject commonRequest) {
        FaqRequest request = requestMapper.requireRequestObject(commonRequest, FaqRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(CommonResponseObject.success(faqs.create(request, CurrentUser.requireId())));
    }

    @Operation(summary = "Replace a FAQ", description = "Request payload is a FaqRequest.")
    @RequestObjectType(FaqRequest.class)
    @PutMapping("/{id}")
    public ResponseEntity<CommonResponseObject> update(@PathVariable Long id,
                                                       @Valid @RequestBody CommonRequestObject commonRequest) {
        FaqRequest request = requestMapper.requireRequestObject(commonRequest, FaqRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(faqs.update(id, request, CurrentUser.requireId())));
    }

    @Operation(summary = "Delete a FAQ")
    @DeleteMapping("/{id}")
    public ResponseEntity<CommonResponseObject> delete(@PathVariable Long id) {
        faqs.delete(id);
        return ResponseEntity.ok(CommonResponseObject.success(CommonConstants.DELETED_MESSAGE, null));
    }
}
