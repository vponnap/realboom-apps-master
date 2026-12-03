import 'package:dio/dio.dart';

import '../cab_booking_constants.dart';
import '../domain/service_area.dart';

/// Maps a failed ride-creation call to a [ServiceAreaIssue] when the ride
/// service refused it for a service-area reason (HTTP 422 with one of
/// [RideAreaErrorCodes]); null for every other failure, which keeps its
/// existing handling.
///
/// The code is looked up in `errorCode`, `code` and `error`, then as the
/// exact or embedded text of `errorMsg`/`message`, so it works whether the
/// ride service adds a dedicated code field to its envelope or puts the code
/// in the message.
ServiceAreaIssue? serviceAreaIssueFromError(Object error) {
  if (error is! DioException) return null;
  final response = error.response;
  if (response == null || response.statusCode != RideAreaErrorCodes.httpStatus) {
    return null;
  }
  final data = response.data;
  if (data is! Map) return null;

  for (final field in RideAreaErrorCodes.codeFields) {
    final issue = _issueForCode(data[field]?.toString().trim());
    if (issue != null) return issue;
  }
  for (final field in RideAreaErrorCodes.messageFields) {
    final message = data[field]?.toString();
    if (message == null) continue;
    for (final code in kServiceAreaIssueByErrorCode.keys) {
      if (message.contains(code)) return kServiceAreaIssueByErrorCode[code];
    }
  }
  return null;
}

/// The place the customer may ask for service in, from a
/// `RIDE_AREA_NOT_SERVED` refusal (its `object` carries `locationId` and
/// `applicationCode`); null for any other failure or when the refused city
/// is not linked to a place.
AreaServiceRequest? areaServiceRequestFromError(Object error) {
  if (error is! DioException) return null;
  final response = error.response;
  if (response == null || response.statusCode != RideAreaErrorCodes.httpStatus) {
    return null;
  }
  final data = response.data;
  if (data is! Map) return null;
  final code = RideAreaErrorCodes.codeFields
      .map((field) => data[field]?.toString().trim())
      .firstWhere((value) => value != null && value.isNotEmpty, orElse: () => null);
  if (code != RideAreaErrorCodes.areaNotServed) return null;
  final details = data[RideAreaErrorCodes.detailsField];
  if (details is! Map) return null;
  final locationId = details[RideAreaErrorCodes.locationIdField]?.toString().trim();
  final applicationCode =
      details[RideAreaErrorCodes.applicationCodeField]?.toString().trim();
  if (locationId == null || locationId.isEmpty) return null;
  if (applicationCode == null || applicationCode.isEmpty) return null;
  return AreaServiceRequest(
      locationId: locationId, applicationCode: applicationCode);
}

ServiceAreaIssue? _issueForCode(String? code) =>
    code == null ? null : kServiceAreaIssueByErrorCode[code];
