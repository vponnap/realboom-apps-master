package com.rider.rideservice.signaling;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** WebRTC signaling envelope (offer/answer/ICE plus room events) relayed between a ride's two parties. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SignalingMessage {
    private String type;
    private String sdp;
    private String candidate;
    private String sdpMid;
    private Integer sdpMLineIndex;
    private String senderId;
    private String targetId;
    private List<String> peerIds;
    private String message;
}
