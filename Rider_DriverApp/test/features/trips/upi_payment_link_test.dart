import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/features/profile/presentation/widgets/upi_id_card.dart';
import 'package:rider_driverapp/features/trips/domain/upi_payment_link.dart';

void main() {
  group('buildUpiPayUri', () {
    test('builds the UPI deep link with the encoded name, a 2-decimal amount, INR and the short ride note', () {
      final uri = buildUpiPayUri(
        upiId: 'Ravi.Kumar@OkHDFC',
        payeeName: 'Ravi Kumar',
        amount: 250,
        rideId: '1a2b3c4d-5e6f-7a8b-9c0d',
      );
      expect(uri, 'upi://pay?pa=ravi.kumar@okhdfc&pn=Ravi%20Kumar&am=250.00&cu=INR&tn=BestRide%20ride%201a2b3c4d');
    });

    test('rounds the amount to 2 decimals and percent-encodes symbols and non-ASCII names', () {
      final uri = buildUpiPayUri(upiId: 'r@ybl', payeeName: "राजेश O'Neil & Co", amount: 186.456, rideId: 'abc');
      final parsed = Uri.parse(uri);
      expect(parsed.queryParameters['am'], '186.46');
      expect(parsed.queryParameters['pn'], "राजेश O'Neil & Co");
      expect(parsed.queryParameters['tn'], 'BestRide ride abc');
      expect(uri, isNot(contains('+')));
      expect(uri, isNot(contains(' ')));
      expect(uri, contains('&cu=INR&'));
    });

    test('a decimal fare keeps exactly two places', () {
      expect(Uri.parse(buildUpiPayUri(upiId: 'ab@ybl', payeeName: 'A', amount: 99.5, rideId: 'r'))
          .queryParameters['am'], '99.50');
    });
  });

  group('UPI id validation', () {
    test('accepts name@bank handles and normalises them', () {
      expect(isValidUpiId('ravi.kumar-1_x@okhdfc'), isTrue);
      expect(isValidUpiId('  Ravi@YBL '), isTrue);
      expect(normalizeUpiId('  Ravi@YBL '), 'ravi@ybl');
      expect(normalizeUpiId('   '), isNull);
    });

    test('refuses malformed ids', () {
      for (final bad in ['ravi', 'r@ybl', 'ravi@y', 'ravi@ok1hdfc', 'ravi kumar@ybl', 'ravi@@ybl', '${'a' * 95}@okhdfc']) {
        expect(isValidUpiId(bad), isFalse, reason: bad);
      }
    });

    test('the payout field allows empty (clears it) and rejects a malformed id', () {
      expect(validateUpiIdInput(''), isNull);
      expect(validateUpiIdInput('ravi@okaxis'), isNull);
      expect(validateUpiIdInput('ravi@'), 'Enter a UPI ID like name@bank');
    });
  });
}
