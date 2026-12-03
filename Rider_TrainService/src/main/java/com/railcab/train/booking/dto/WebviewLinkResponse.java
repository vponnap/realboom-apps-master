package com.railcab.train.booking.dto;

/**
 * The signed link the app opens in its web view to hand the booking to IRCTC.
 *
 * @param url absolute URL of the public web view endpoint, signed for this booking
 */
public record WebviewLinkResponse(String url) {
}
