import '../support_constants.dart';

/// The first characters of a ride id, as shown on a ticket about that ride (e.g. "3f9a12bc").
String shortRideId(String rideId) =>
    rideId.length <= SupportCodes.shortRideIdLength ? rideId : rideId.substring(0, SupportCodes.shortRideIdLength);
