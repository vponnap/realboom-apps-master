package com.railcab.train.admin.vikalp.dto;

/**
 * One booking that opted for Vikalp (alternate trains), with its latest opt-in.
 *
 * @param bookingId       booking id
 * @param clientTxnId     booking's client transaction id
 * @param pnr             PNR, when issued
 * @param trainName       the originally booked train
 * @param journeyDate     journey date (ISO-8601), when known
 * @param optedAt         when the latest opt-in was accepted (ISO-8601), when recorded
 * @param selectedTrains  how many alternate trains were chosen in the latest opt-in
 * @param specialTrainFlag 1 when special trains were included, else 0
 * @param irctcMessage    IRCTC's status message for the latest opt-in
 * @param optInCount      how many opt-ins the booking has
 */
public record VikalpAllotmentItem(Long bookingId, String clientTxnId, String pnr, String trainName,
                                  String journeyDate, String optedAt, int selectedTrains, String specialTrainFlag,
                                  String irctcMessage, int optInCount) {
}
