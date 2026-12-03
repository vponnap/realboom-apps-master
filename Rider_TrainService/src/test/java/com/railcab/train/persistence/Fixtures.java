package com.railcab.train.persistence;

import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.traveluser.persistence.TravelUser;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Builders for valid test rows. */
final class Fixtures {

    private Fixtures() {
    }

    static TrainBooking booking(String userId, String clientTxnId) {
        TrainBooking b = new TrainBooking();
        b.setUserId(userId);
        b.setIrctcUserLogin("login_" + userId);
        b.setClientTxnId(clientTxnId);
        b.setTrainNo("12345");
        b.setTrainName("Test Express");
        b.setFromStn("NDLS");
        b.setToStn("BCT");
        b.setBoardingPoint("NDLS");
        b.setJourneyDate(LocalDate.of(2030, 1, 15));
        b.setJClass("3A");
        b.setJQuota("GN");
        b.setPassengers("[{\"name\":\"A\"}]");
        b.setTotalAmount(new BigDecimal("1500.50"));
        return b;
    }

    static TrainCancellation cancellation(Long bookingId, String agentCanTxnId, String refund) {
        TrainCancellation c = new TrainCancellation();
        c.setBookingId(bookingId);
        c.setClientTxnId("txn");
        c.setAgentCanTxnId(agentCanTxnId);
        c.setPsgnToken("1");
        c.setRefundAmount(new BigDecimal(refund));
        return c;
    }

    static IrctcAccount account(String userId, String login) {
        IrctcAccount a = new IrctcAccount();
        a.setUserId(userId);
        a.setIrctcUserLogin(login);
        return a;
    }

    static TravelUser traveller(String userId, String name, String gender) {
        TravelUser t = new TravelUser();
        t.setUserId(userId);
        t.setFullName(name);
        t.setAge(30);
        t.setGender(gender);
        return t;
    }
}
