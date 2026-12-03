import 'package:flutter_test/flutter_test.dart';
import 'package:rider_driverapp/core/storage/bank_details_store.dart';
import 'package:rider_driverapp/features/profile/data/payout_account_repository.dart';

import '../../support/fake_http.dart';

void main() {
  late Map<String, dynamic> sent;
  late FakeHttpAdapter adapter;

  setUp(() {
    sent = {};
    adapter = FakeHttpAdapter((o) async {
      if (o.method == 'PUT') sent = Map<String, dynamic>.from(o.data as Map);
      return (200, {
        'status': true,
        'object': {
          'accountHolderName': 'Ravi Kumar',
          'accountNumberMasked': 'XXXXXXXX9012',
          'ifscCode': 'HDFC0001234',
          'upiId': sent['upiId'] ?? 'ravi@okhdfc',
        },
      });
    });
  });

  test('the UPI id comes back unmasked on the payout account', () async {
    final account = await PayoutAccountRepository(fakeDio(adapter)).fetch('d1');
    expect(account!.upiId, 'ravi@okhdfc');
  });

  test('an empty UPI id is read as none', () {
    final account = PayoutAccount.fromJson(
        {'accountHolderName': 'A', 'accountNumberMasked': 'X', 'ifscCode': 'I', 'upiId': ' '});
    expect(account.upiId, isNull);
  });

  test('saving the UPI id on an existing account leaves the account number out', () async {
    const current = PayoutAccount(
        accountHolderName: 'Ravi Kumar', accountNumberMasked: 'XXXXXXXX9012', ifscCode: 'hdfc0001234', bankName: 'HDFC');

    final saved = await PayoutAccountRepository(fakeDio(adapter)).saveUpiId('d1', upiId: 'ravi@okaxis', current: current);

    expect(adapter.requests.single.path, '/v1/dispatch/drivers/d1/payout-account');
    expect(sent, {'accountHolderName': 'Ravi Kumar', 'ifscCode': 'HDFC0001234', 'bankName': 'HDFC', 'upiId': 'ravi@okaxis'});
    expect(saved!.upiId, 'ravi@okaxis');
  });

  test('clearing sends upiId null', () async {
    const current = PayoutAccount(accountHolderName: 'Ravi Kumar', accountNumberMasked: 'X', ifscCode: 'HDFC0001234');
    await PayoutAccountRepository(fakeDio(adapter)).saveUpiId('d1', upiId: null, current: current);
    expect(sent.containsKey('upiId'), isTrue);
    expect(sent['upiId'], isNull);
  });

  test('without a profile account the device details create it, and without either it throws', () async {
    final repo = PayoutAccountRepository(fakeDio(adapter));
    await repo.saveUpiId('d1',
        upiId: 'ravi@okaxis',
        device: const BankDetails(accountHolderName: 'Ravi Kumar', accountNumber: '123456789', ifscCode: 'hdfc0001234'));
    expect(sent['accountNumber'], '123456789');
    expect(sent['ifscCode'], 'HDFC0001234');

    expect(() => repo.saveUpiId('d1', upiId: 'ravi@okaxis'), throwsStateError);
  });
}
