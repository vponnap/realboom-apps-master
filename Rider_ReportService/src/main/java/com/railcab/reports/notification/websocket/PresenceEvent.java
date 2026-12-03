package com.railcab.reports.notification.websocket;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class PresenceEvent {
    private String username;
    private String status; // ONLINE / OFFLINE
}
