package com.railcab.uam.application.client;

import com.railcab.uam.application.client.ApiClient;

public record ApiClientCreated(ApiClient client, String clientSecret) {
}
