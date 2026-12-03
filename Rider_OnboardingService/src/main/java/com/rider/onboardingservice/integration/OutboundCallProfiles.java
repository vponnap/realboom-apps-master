package com.rider.onboardingservice.integration;

import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;


/**
 * The resilience profile of each downstream this service calls. The call timeouts sit just above the matching Netty
 * response timeouts in {@code WebClientConfig}, so the caller gives up first with a clear "timed out" instead of a
 * half-closed connection. Calls that create something without a key (review start, UAM register, DMS upload) are made
 * UNSAFE at the call site, which means they are never repeated.
 */
public final class OutboundCallProfiles {

    private OutboundCallProfiles() {
    }

    public static ResilientCaller workflow() {
        return new ResilientCaller(IntegrationConstants.CALLER_WORKFLOW, ResilienceProfile.defaults().withCallTimeout(IntegrationConstants.SHORT_CALL_TIMEOUT).withMaxAttempts(IntegrationConstants.RETRYING_MAX_ATTEMPTS));
    }

    public static ResilientCaller uam() {
        return new ResilientCaller(IntegrationConstants.CALLER_UAM, ResilienceProfile.defaults().withCallTimeout(IntegrationConstants.SHORT_CALL_TIMEOUT).withMaxAttempts(IntegrationConstants.RETRYING_MAX_ATTEMPTS));
    }

    public static ResilientCaller customerService() {
        return new ResilientCaller(IntegrationConstants.CALLER_CUSTOMER_SERVICE, ResilienceProfile.defaults().withCallTimeout(IntegrationConstants.SHORT_CALL_TIMEOUT).withMaxAttempts(IntegrationConstants.RETRYING_MAX_ATTEMPTS));
    }

    public static ResilientCaller matrimonyService() {
        return new ResilientCaller(IntegrationConstants.CALLER_MATRIMONY_SERVICE, ResilienceProfile.defaults().withCallTimeout(IntegrationConstants.SHORT_CALL_TIMEOUT).withMaxAttempts(IntegrationConstants.RETRYING_MAX_ATTEMPTS));
    }

    public static ResilientCaller dispatchService() {
        return new ResilientCaller(IntegrationConstants.CALLER_DISPATCH_SERVICE, ResilienceProfile.defaults().withCallTimeout(IntegrationConstants.SHORT_CALL_TIMEOUT).withMaxAttempts(IntegrationConstants.RETRYING_MAX_ATTEMPTS));
    }

    /** Rider_FranchiseService: reads and the idempotent driver-membership create are all SAFE to repeat. */
    public static ResilientCaller franchise() {
        return new ResilientCaller(IntegrationConstants.CALLER_FRANCHISE, ResilienceProfile.defaults().withCallTimeout(IntegrationConstants.SHORT_CALL_TIMEOUT).withMaxAttempts(IntegrationConstants.RETRYING_MAX_ATTEMPTS));
    }

    /** Uploads: never retried, long timeout (DMS scans and stores the file before answering). */
    public static ResilientCaller dmsUploads() {
        return new ResilientCaller(IntegrationConstants.CALLER_DMS_UPLOAD, ResilienceProfile.defaults().withCallTimeout(IntegrationConstants.DMS_UPLOAD_CALL_TIMEOUT).withMaxAttempts(IntegrationConstants.SINGLE_ATTEMPT));
    }

    public static ResilientCaller dmsReads() {
        return new ResilientCaller(IntegrationConstants.CALLER_DMS_READ, ResilienceProfile.defaults().withCallTimeout(IntegrationConstants.DMS_READ_CALL_TIMEOUT).withMaxAttempts(IntegrationConstants.RETRYING_MAX_ATTEMPTS));
    }

    public static ResilientCaller nms() {
        return new ResilientCaller(IntegrationConstants.CALLER_NMS, ResilienceProfile.defaults().withCallTimeout(IntegrationConstants.NMS_CALL_TIMEOUT).withMaxAttempts(IntegrationConstants.SINGLE_ATTEMPT));
    }
}
