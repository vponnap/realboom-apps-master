package com.matrimonial.api.controller.ops.relationship;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.AddRmNoteRequest;
import com.matrimonial.api.dto.AssignRmRequest;
import com.matrimonial.api.dto.RmAssignmentResponse;
import com.matrimonial.api.dto.RmNoteResponse;
import com.matrimonial.api.service.ops.RmCaseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/ops")
@RequiredArgsConstructor
public class OpsRmController {

    private final RmCaseService rmCaseService;

    @PutMapping("/profiles/{profileId}/rm-assignment")
    public ResponseEntity<RmAssignmentResponse> assign(Authentication authentication, @PathVariable String profileId,
                                                         @RequestBody(required = false) AssignRmRequest request) {
        if (request != null && request.isAuto()) {
            rmCaseService.requestAutomaticAssignment(profileId);
            return ResponseEntity.accepted().build();
        }
        return ResponseEntity.ok(rmCaseService.assign(authentication.getName(), profileId,
                request != null ? request : new AssignRmRequest()));
    }

    @GetMapping("/profiles/{profileId}/rm-assignment")
    public ResponseEntity<RmAssignmentResponse> getAssignment(@PathVariable String profileId) {
        return ResponseEntity.ok(rmCaseService.getAssignment(profileId));
    }

    @GetMapping("/rm-assignments/mine")
    public ResponseEntity<Page<RmAssignmentResponse>> listMine(Authentication authentication,
                                                                  @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(rmCaseService.listMine(authentication.getName(), pageable));
    }

    @PostMapping("/profiles/{profileId}/rm-notes")
    public ResponseEntity<RmNoteResponse> addNote(Authentication authentication, @PathVariable String profileId,
                                                   @Valid @RequestBody AddRmNoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(rmCaseService.addNote(authentication.getName(), profileId, request));
    }

    @GetMapping("/profiles/{profileId}/rm-notes")
    public ResponseEntity<Page<RmNoteResponse>> listNotes(@PathVariable String profileId,
                                                             @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(rmCaseService.listNotes(profileId, pageable));
    }
}
