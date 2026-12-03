/// Files allowed to use raw `DateFormat` / `.toLocal()` outside the timezone facade, with the reason.
const Map<String, String> dateDisplayGuardAllowlist = <String, String>{
  'lib/features/account/services/data_export_pdf_service.dart':
      '`DateFormat(yyyy-MM-dd)` of DateTime.now() builds the exported PDF file name (not display of a server value).',
};
