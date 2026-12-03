package com.railcab.train.ticket;

import java.util.Map;
import java.util.Set;

/**
 * Static content of the ERS: food labels, the stylesheet and the fixed instruction block. The HTML is
 * XHTML consumed by openhtmltopdf, so only numeric character references are used (never named ones
 * such as nbsp). Nothing here loads a remote resource.
 */
public final class TicketConstants {

    private TicketConstants() {
    }

    /** IRCTC irctc status values that mean a ticket was issued. */
    public static final Set<String> TICKETED_STATUSES = Set.of("SUCCESS", "CNF", "CONFIRMED", "BOOKED");

    /** Optional bundled fonts on the classpath (skipped when absent): Latin text and Devanagari text. */
    public static final String FONT_LATIN_RESOURCE = "/ticket/fonts/NotoSans-Regular.ttf";
    /** Optional bundled Devanagari font on the classpath. */
    public static final String FONT_DEVANAGARI_RESOURCE = "/ticket/fonts/NotoSansDevanagari-Regular.ttf";
    /** CSS font family the optional fonts are registered under. */
    public static final String FONT_FAMILY = "TicketSans";

    /** QR code size in pixels. */
    public static final int QR_SIZE = 220;

    /** IRCTC food code to label. */
    public static final Map<String, String> FOOD_LABEL = Map.of(
            "V", "Veg", "D", "No Food", "J", "Jain Meal", "F", "Veg (Diabetic)", "G", "Non Veg (Diabetic)",
            "T", "Tea/Coffee", "E", "Evening Snacks (Veg)", "N", "Non Veg");

    /** Stylesheet (flex layouts are expressed as tables because openhtmltopdf has no flexbox). */
    public static final String CSS = "      @page { size: A4; margin: 14px; }\n"
            + "      * { box-sizing: border-box; }\n"
            + "      body { margin: 0; padding: 0; font-family: 'TicketSans', Helvetica, Arial, sans-serif; background: #ffffff; color: #333333; }\n"
            + "      .page { width: 100%; border: 1.2px solid #2f2f2f; background: #ffffff; }\n"
            + "      .inner { padding: 0; }\n"
            + "      .title { text-align: center; font-size: 28px; line-height: 1.1; font-weight: bold; color: #333333; padding-top: 6px; margin-bottom: 2px; }\n"
            + "      .header-top { margin: 0 6px 0 6px; }\n"
            + "      .logo-row { display: table; width: 100%; table-layout: fixed; padding-top: 2px; }\n"
            + "      .logo-cell { display: table-cell; vertical-align: middle; text-align: center; font-size: 15px; font-weight: bold; color: #1e3a8a; }\n"
            + "      .logo-cell.left { text-align: left; width: 30%; }\n"
            + "      .logo-cell.right { text-align: right; width: 30%; }\n"
            + "      .logo-cell.center { width: 40%; color: #F47B36; font-size: 18px; }\n"
            + "      .journey-strip { border-bottom: 1px solid #444; margin-top: 0; padding: 8px 8px 6px 8px; }\n"
            + "      .journey-table { width: 100%; border-collapse: collapse; table-layout: fixed; }\n"
            + "      .journey-table td { vertical-align: bottom; border: none; padding: 0; }\n"
            + "      .journey-table .from { width: 40%; text-align: left; }\n"
            + "      .journey-table .mid { width: 20%; text-align: center; vertical-align: middle; }\n"
            + "      .journey-arrow { font-size: 30px; color: #e65100; font-weight: bold; }\n"
            + "      .journey-table .to { width: 40%; text-align: right; }\n"
            + "      .boarding-arrow { display: inline-block; background: #1e88e5; color: #ffffff; font-size: 14px; font-weight: bold; padding: 6px 18px; margin-bottom: 4px; }\n"
            + "      .journey-label { font-size: 18px; color: #7b7b7b; margin-bottom: 4px; }\n"
            + "      .station-main { font-size: 17px; font-weight: bold; color: #333; margin-bottom: 4px; }\n"
            + "      .time-line { font-size: 16px; font-weight: bold; color: #333; }\n"
            + "      .summary-grid { border-bottom: 1px solid #444; padding: 0; }\n"
            + "      .summary-table { width: 100%; border-collapse: collapse; table-layout: fixed; }\n"
            + "      .summary-table td { border: none; text-align: center; padding: 12px 4px 10px 4px; vertical-align: top; }\n"
            + "      .sum-label { font-size: 16px; color: #7c7c7c; margin-bottom: 18px; }\n"
            + "      .sum-value { font-size: 15px; font-weight: bold; color: #333; }\n"
            + "      .sum-green { color: #355f38; text-decoration: underline; }\n"
            + "      .section { padding: 12px 10px 0 10px; }\n"
            + "      .section-title { font-size: 24px; font-weight: normal; color: #222; margin: 0 0 6px 0; }\n"
            + "      .passenger-table { width: 100%; border-collapse: collapse; table-layout: auto; }\n"
            + "      .passenger-table th, .passenger-table td { border: none; padding: 3px 4px; font-size: 15px; color: #333; word-wrap: break-word; overflow-wrap: break-word; }\n"
            + "      .passenger-table th { font-weight: normal; color: #7a7a7a; text-align: left; padding-bottom: 8px; }\n"
            + "      .passenger-table td { font-weight: bold; }\n"
            + "      .passenger-table .center { text-align: center; }\n"
            + "      .passenger-table .serial { width: 42px; }\n"
            + "      .passenger-table .namecol { width: 26%; }\n"
            + "      .divider { border-bottom: 1px solid #444; margin: 8px 0 0 0; }\n"
            + "      .acronyms { padding: 12px 10px 4px 10px; }\n"
            + "      .acronym-label { font-size: 14px; color: #444; margin-bottom: 12px; }\n"
            + "      .acronym-row { display: table; width: 100%; font-size: 15px; color: #444; margin-bottom: 16px; }\n"
            + "      .acronym-row > div { display: table-cell; }\n"
            + "      .txn { font-size: 15px; font-weight: bold; margin-bottom: 14px; }\n"
            + "      .slogan1, .slogan2 { font-size: 14px; color: #444; margin-bottom: 8px; }\n"
            + "      .payment-wrap { display: table; width: 100%; padding: 8px 10px 12px 10px; }\n"
            + "      .payment-left { display: table-cell; vertical-align: top; }\n"
            + "      .payment-left .payment-heading { font-size: 26px; font-weight: bold; margin-bottom: 8px; }\n"
            + "      .pay-line { font-size: 15px; color: #444; margin-bottom: 8px; }\n"
            + "      .qr-side { display: table-cell; width: 245px; text-align: center; padding-top: 8px; vertical-align: top; }\n"
            + "      .qr-side img { width: 205px; height: 205px; }\n"
            + "      .bold-note-block { border-top: 1px solid #444; border-bottom: 1px solid #444; padding: 12px 10px; }\n"
            + "      .bold-note { font-size: 14px; font-weight: bold; color: #3a3a3a; line-height: 1.55; margin-bottom: 6px; }\n"
            + "      .agent-section { padding: 6px 10px 0 10px; }\n"
            + "      .agent-title { font-size: 26px; font-weight: bold; margin-bottom: 8px; }\n"
            + "      .agent-line { font-size: 15px; color: #444; margin-bottom: 10px; }\n"
            + "      .agent-name { color: #F47B36; font-weight: bold; font-size: 16px; }\n"
            + "      .idproof { padding: 10px; font-size: 14px; font-weight: bold; color: #333; line-height: 1.65; }\n"
            + "      .gst-section { padding: 0 10px 0 10px; }\n"
            + "      .gst-title { font-size: 16px; font-weight: bold; margin-bottom: 10px; }\n"
            + "      .gst-line { font-size: 15px; color: #444; margin-bottom: 12px; }\n"
            + "      .gst-sub { font-size: 16px; font-weight: bold; margin: 8px 0 10px 0; }\n"
            + "      .gst-double { display: table; width: 100%; font-size: 15px; color: #444; margin-bottom: 12px; }\n"
            + "      .gst-double > div { display: table-cell; width: 50%; }\n"
            + "      .gst-triple { display: table; width: 100%; font-size: 15px; color: #444; margin-bottom: 12px; }\n"
            + "      .gst-triple > div { display: table-cell; width: 33%; }\n"
            + "      .gst-bold { font-weight: bold; color: #333; }\n"
            + "      .instructions-wrap { border-top: 1px solid #444; margin-top: 8px; padding: 10px 10px 0 10px; }\n"
            + "      .instructions-title { font-size: 18px; font-weight: bold; margin-bottom: 8px; }\n"
            + "      .instructions-list { font-size: 14px; color: #444; line-height: 1.6; }\n"
            + "      .instructions-list p { margin: 0 0 6px 0; }\n"
            + "      .charge-lines { margin: 10px 0 6px 0; line-height: 1.8; }\n"
            + "      .cc-banner { width: 100%; margin-top: 12px; background: #c51818; color: #fff; padding: 8px 12px; }\n"
            + "      .cc-main { font-size: 22px; font-weight: bold; line-height: 1.05; color: #ffd32a; }\n"
            + "      .cc-main .white { color: #fff; }\n"
            + "      .cc-sub { font-size: 11px; line-height: 1.25; margin-top: 4px; color: #ffd7d7; font-weight: bold; }\n"
            + "      .cyber-banner { display: table; width: 100%; margin-top: 10px; margin-bottom: 10px; background: #b42a00; color: #fff; }\n"
            + "      .cyber-col { display: table-cell; width: 40%; padding: 8px 12px; font-size: 15px; font-weight: bold; line-height: 1.25; text-align: left; vertical-align: middle; }\n"
            + "      .cyber-col.center { width: 20%; text-align: center; padding: 4px; }\n"
            + "      .help-circle { font-size: 12px; font-weight: bold; text-align: center; }\n"
            + "      .help-circle .big { font-size: 25px; line-height: 1; }\n";

    /** Fixed instruction block and banners printed at the end of the ERS. */
    public static final String INSTRUCTIONS_AND_BANNERS = "        <div class=\"instructions-wrap\">\n"
            + "          <div class=\"instructions-title\">Instructions</div>\n"
            + "          <div class=\"instructions-list\">\n"
            + "            <p>1. Prescribed Original ID proofs are:- Voter Identity Card / Passport / PAN Card / Driving License / Photo ID card issued by Central / StateGovt./ Public Sector Undertakings of State / Central Government, District Administrations, Municipal bodies and Panchayat Administrations which are having serial number / Student Identity Card with photograph issued by recognized School or College for their students / Nationalized Bank Passbook with photograph / Credit Cards issued by Banks with laminated photograph / Unique Identification Card \"Aadhaar\", m - Aadhaar, eAadhaar. / Passenger showing the Aadhaar / Driving Licence from the \"Issued Document\" section by logging into his / her DigiLocker account considered as valid proof of identity. (Documents uploaded by the user i.e.the document in \"Uploaded Document\" section will not be considered as a valid proof of identity).</p>\n"
            + "            <p>2. PNRs having fully waitlisted status will be dropped and automatic refund of the booking amount shall be credited to the account used for payment for booking of the ticket.Fully waitlisted e - ticket are not allowed to board the train.However, the names of PARTIALLY waitlisted / confirmed and RAC ticket passenger will appear in the chart and will be allowed to board the train.</p>\n"
            + "            <p>3. Passengers travelling on a fully waitlisted e-ticket will be treated as Ticketless.</p>\n"
            + "            <p>4. Obtain certificate from the TTE /Conductor in case of (a) PARTIALLY waitlisted e-ticket when LESS NO. OF PASSENGERS travel, (b)A.C FAILURE, (c)TRAVEL IN LOWER CLASS. This original certificate must be sent to GGM (IT), IRCTC, Internet Ticketing Centre, 2nd Floor, Tower-D, World Trade Centre, Nauroji Nagar, New Delhi- 110029, after filing TDR online within prescribed time for claiming refund.</p>\n"
            + "            <p>5. In case, on a party e-ticket or a family e-ticket issued for travel of more than one passenger, some passengers have confirmed reservation and others are on RAC or waiting list, full refund of fare, less clerkage, shall be admissible for confirmed passengers also subject to the condition that the ticket shall be cancelled online or online TDR shall be filed for all the passengers upto thirty minutes before the scheduled departure of the train.</p>\n"
            + "            <p>6. In case of train cancellation on its entire run, full refund is granted automatically by the system. However, if the train is cancelled partially on its run or diverted and not touching boarding / destination station, passengers are required to file online TDR within 72 hours of scheduled departure of the train from passengers boarding station.</p>\n"
            + "            <p>7. Never purchase e-ticket from unauthorized agents or persons using their personal IDs for commercial purposes. Such tickets are liable to be cancelled and forfeited without any refund of money, under section(143) of the Indian Railway Act 1989.List of authorized agents are available on www.irctc.com E - Ticket Agent Locator.</p>\n"
            + "            <p>8. For detail, Rules, Refund rules, Terms &amp; Conditions of E-Ticketing services, Travel Insurance facility etc. Please visit www.irctc.co.in</p>\n"
            + "            <p>9. While booking this ticket, you have agreed of having read the Health Protocol of Destination State of your travel. You are again advised to clearly read the Health Protocol advisory of destination state before start of your travel and follow them properly.</p>\n"
            + "            <p>10. The FIR forms are available with on board ticket checking staff, train guard and train escorting RPF/GRP staff.</p>\n"
            + "            <p>11. Variety of meals available in more than 1500 trains. For delivery of meal of your choice on your seat log on to www.ecatering.irctc.co.in or call 1323 Toll Free.For any suggestions / complaints related to Catering services, contact Toll Free No. 1800 - 111 - 321(07.00 hrs to 22.00 hrs)</p>\n"
            + "            <div class=\"charge-lines\">\n"
            + "              <div>12. E-ticket cancellations are permitted through respective agent only</div>\n"
            + "              <div>Agent Service Charge for E-Ticket inclusive of tax (nonrefundable)</div>\n"
            + "              <div>Class&#160;&#160;&#160;&#160;&#160;&#160;&#160;&#160;&#160;&#160;&#160;&#160;&#160;&#160;&#160;&#160;Service Charge</div>\n"
            + "              <div>Non - AC class&#160;&#160;&#160;&#160;&#160;&#160;Rs.20/-</div>\n"
            + "              <div>AC class including FC&#160;&#160;&#160;&#160;Rs.40/-</div>\n"
            + "            </div>\n"
            + "            <p>14. National Consumer Helpline (NCH) Toll Free Number: 1800-11-400 or 14404</p>\n"
            + "            <p>15. You can book unreserved ticket from UTS APP or ATVMs (Automatic Ticket Vending Machines) located in Railway Stations.</p>\n"
            + "            <p>For e-ticket booking ,cancellation and refund assistance , Please contact us at 14646 / 08044647999 /08035734999 or raise query at https://equery.irctc.co.in</p>\n"
            + "          </div>\n\n"
            + "          <div class=\"cc-banner\">\n"
            + "            <div class=\"cc-main\"><span class=\"white\">IRCTC Customer Care No :</span> 14646</div>\n"
            + "            <div class=\"cc-sub\">IRCTC Never ask for your Personal banking information such as Debit / Credit Card Number / OTP / PIN /CVV PAN or Date of Birth or Ask to install any app for customer complaint</div>\n"
            + "          </div>\n\n"
            + "          <div class=\"cyber-banner\">\n"
            + "            <div class=\"cyber-col\">&#2309;&#2327;&#2352; &#2310;&#2346; &#2321;&#2344;&#2354;&#2366;&#2311;&#2344; &#2336;&#2327;&#2368; &#2325;&#2375; &#2358;&#2367;&#2325;&#2366;&#2352; &#2361;&#2376;&#2306;<br/>If you are a victim of cybercrime</div>\n"
            + "            <div class=\"cyber-col center\"><div class=\"help-circle\"><div>Helpline No.</div><div class=\"big\">1930</div></div></div>\n"
            + "            <div class=\"cyber-col\">Helpline No.1930<br/>and register your complaint at<br/>www.cybercrime.gov.in</div>\n"
            + "          </div>\n"
            + "        </div>\n";
}
