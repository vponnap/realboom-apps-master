import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'secure_storage.dart';

final bankDetailsStoreProvider = Provider<BankDetailsStore>((ref) {
  return BankDetailsStore(ref.watch(secureStorageProvider));
});

/// The driver's payout bank details. No backend service stores them, so they
/// are kept only on this device, in secure storage, and sent with each payout
/// request.
class BankDetails {
  const BankDetails({
    this.accountHolderName = '',
    this.accountNumber = '',
    this.ifscCode = '',
    this.bankName = '',
  });

  final String accountHolderName;
  final String accountNumber;
  final String ifscCode;
  final String bankName;

  bool get isComplete =>
      accountHolderName.isNotEmpty &&
      accountNumber.isNotEmpty &&
      ifscCode.isNotEmpty &&
      bankName.isNotEmpty;

  bool get isEmpty =>
      accountHolderName.isEmpty &&
      accountNumber.isEmpty &&
      ifscCode.isEmpty &&
      bankName.isEmpty;
}

class BankDetailsStore {
  BankDetailsStore(this._storage);

  final SecureStorageService _storage;

  static const _holderKey = 'driverBankAccountHolderName';
  static const _accountKey = 'driverBankAccountNumber';
  static const _ifscKey = 'driverBankIfscCode';
  static const _bankNameKey = 'driverBankName';

  Future<String> getAccountHolderName() async => await _storage.readValue(_holderKey) ?? '';
  Future<String> getAccountNumber() async => await _storage.readValue(_accountKey) ?? '';
  Future<String> getIfscCode() async => await _storage.readValue(_ifscKey) ?? '';
  Future<String> getBankName() async => await _storage.readValue(_bankNameKey) ?? '';

  Future<void> setAccountHolderName(String value) => _storage.writeValue(_holderKey, value);
  Future<void> setAccountNumber(String value) => _storage.writeValue(_accountKey, value);
  Future<void> setIfscCode(String value) => _storage.writeValue(_ifscKey, value);
  Future<void> setBankName(String value) => _storage.writeValue(_bankNameKey, value);

  Future<BankDetails> load() async => BankDetails(
        accountHolderName: await getAccountHolderName(),
        accountNumber: await getAccountNumber(),
        ifscCode: await getIfscCode(),
        bankName: await getBankName(),
      );

  Future<void> save(BankDetails details) async {
    await setAccountHolderName(details.accountHolderName);
    await setAccountNumber(details.accountNumber);
    await setIfscCode(details.ifscCode);
    await setBankName(details.bankName);
  }
}
