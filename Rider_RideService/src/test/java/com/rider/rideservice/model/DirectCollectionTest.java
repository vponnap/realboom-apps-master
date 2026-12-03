package com.rider.rideservice.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DirectCollectionTest {

    @Test
    void cashAndUpiInAnyCaseAndNoMethodAreDirect() {
        for (String method : new String[] {"Cash", "CASH", "cash", " UPI ", "upi", null, "", "  "}) {
            assertThat(DirectCollection.isDirect(method)).as(String.valueOf(method)).isTrue();
        }
    }

    @Test
    void cardWalletAndGatewayAreNot() {
        for (String method : new String[] {"Card", "Wallet", "RAZORPAY", "UPI_GATEWAY"}) {
            assertThat(DirectCollection.isDirect(method)).as(method).isFalse();
        }
    }

    @Test
    void theStoredChannelIsReadLeniently() {
        assertThat(DirectCollection.channelOf("UPI")).isEqualTo(CashCollectionChannel.UPI);
        assertThat(DirectCollection.channelOf(" cash ")).isEqualTo(CashCollectionChannel.CASH);
        assertThat(DirectCollection.channelOf(null)).isNull();
        assertThat(DirectCollection.channelOf("CHEQUE")).isNull();
    }
}
