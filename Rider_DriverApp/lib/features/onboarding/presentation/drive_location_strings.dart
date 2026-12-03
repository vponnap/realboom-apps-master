/// Texts of the "Where will you drive?" registration step.
class DriveLocationStrings {
  const DriveLocationStrings._();

  static const String title = 'Where will you drive?';
  static const String intro =
      'Choose the organization and the city you will drive in. You can join a local franchise or drive directly for the company.';
  static const String organizationLabel = 'Organization *';
  static const String organizationRequired = 'Choose an organization.';
  static const String organizationsFailed = 'We couldn\'t load the organizations.';
  static const String cityLabel = 'City';
  static const String franchiseHeading = 'Who will you drive for?';
  static const String companyRun = 'Company-run (no franchise)';
  static const String companyRunHint = 'Drive directly for the company.';
  static const String noFranchises = 'There are no franchises to join yet. You will drive directly for the company.';
  static const String franchisesFailed = 'We couldn\'t load the franchises. You can try again or drive directly for the company.';
  static const String chooseFranchise = 'Choose a franchise or company-run.';
  static const String retry = 'Try again';
  static const String continueLabel = 'Continue';
  static const String back = 'Back';
}
