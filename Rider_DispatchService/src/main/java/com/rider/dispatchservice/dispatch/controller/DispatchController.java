package com.rider.dispatchservice.dispatch.controller;

import com.rider.dispatchservice.dispatch.dto.AcceptOfferRequest;
import com.rider.dispatchservice.dispatch.dto.DeclineOfferRequest;
import com.rider.dispatchservice.dispatch.dto.OfferBatchResponse;
import com.rider.dispatchservice.dispatch.dto.SearchDispatchRequest;
import com.rider.dispatchservice.dispatch.service.DispatchConstants;
import com.rider.dispatchservice.dispatch.service.DispatchService;
import com.rider.dispatchservice.shared.dto.ResponseObject;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(DispatchConstants.DISPATCH_API_PATH)
@RequiredArgsConstructor
public class DispatchController {

    private final DispatchService dispatchService;

    @PostMapping("/rides/{rideId}/search")
    public ResponseEntity<ResponseObject> search(@PathVariable String rideId,
                                                  @RequestBody(required = false) SearchDispatchRequest request) {
        SearchDispatchRequest effective = request != null ? request : new SearchDispatchRequest();
        OfferBatchResponse offerBatch = dispatchService.searchAndOffer(rideId, effective);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(offerBatch).build());
    }

    @PostMapping("/offers/{rideId}/accept")
    public ResponseEntity<ResponseObject> accept(@PathVariable String rideId,
                                                  @Valid @RequestBody AcceptOfferRequest request) {
        dispatchService.acceptOffer(rideId, request.getDriverId());
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(null).build());
    }

    @PostMapping("/offers/{rideId}/decline")
    public ResponseEntity<ResponseObject> decline(@PathVariable String rideId,
                                                   @Valid @RequestBody DeclineOfferRequest request) {
        dispatchService.declineOffer(rideId, request.getDriverId(), request.getReason());
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(null).build());
    }
}
