package com.rider.workflowservice.service;

/**
 * Names and messages of the generic four-eyes rule: an instance started with {@code fourEyes=true} and a
 * {@code makerId} can never be claimed, decided or assigned by that maker (see {@link TaskAccess#isBarredByFourEyes}).
 */
public final class FourEyesConstants {

    /** Instance variable: when true (boolean or the text "true"), the maker may not act on the instance's tasks. */
    public static final String VAR_FOUR_EYES = "fourEyes";
    /** Instance variable: the user id of the person who made the request. */
    public static final String VAR_MAKER_ID = "makerId";

    /** The 403 message for the maker trying to claim or complete their own request. */
    public static final String MAKER_MESSAGE = "You made this request, so someone else must review it.";
    /** The 403 message for a task being handed to the maker. */
    public static final String MAKER_ASSIGN_MESSAGE = "This task cannot be assigned to the person who made the request.";

    private FourEyesConstants() {
    }
}
