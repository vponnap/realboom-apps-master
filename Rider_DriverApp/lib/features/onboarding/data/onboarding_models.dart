/// Mirrors Rider_OnboardingService's dto package exactly (FieldType, SchemaField, SchemaStep,
/// OnboardingSchemaDefinition, OnboardingSchemaResponse, SubmissionResponse) — see that
/// service's javadoc for why there's no separate mapping layer on the backend either.
enum OnboardingFieldType {
  text,
  number,
  date,
  select,
  checkbox,
  document,
  phone,
  email,
  currency,
  unknown;

  static OnboardingFieldType fromJson(String? value) {
    switch (value) {
      case 'TEXT':
        return OnboardingFieldType.text;
      case 'NUMBER':
        return OnboardingFieldType.number;
      case 'DATE':
        return OnboardingFieldType.date;
      case 'SELECT':
        return OnboardingFieldType.select;
      case 'CHECKBOX':
        return OnboardingFieldType.checkbox;
      case 'DOCUMENT':
        return OnboardingFieldType.document;
      case 'PHONE':
        return OnboardingFieldType.phone;
      case 'EMAIL':
        return OnboardingFieldType.email;
      case 'CURRENCY':
        return OnboardingFieldType.currency;
      default:
        return OnboardingFieldType.unknown;
    }
  }
}

class OnboardingSchemaField {
  const OnboardingSchemaField({
    required this.key,
    required this.label,
    required this.type,
    required this.required,
    this.options = const [],
    this.optionLabels = const {},
    this.documentCategory,
    this.pattern,
    this.patternErrorMessage,
    this.minLength,
    this.maxLength,
  });

  factory OnboardingSchemaField.fromJson(Map<String, dynamic> json) {
    final rawLabels = json['optionLabels'];
    return OnboardingSchemaField(
      optionLabels: rawLabels is Map
          ? {
              for (final e in rawLabels.entries)
                if (e.key != null && e.value != null) e.key.toString(): e.value.toString(),
            }
          : const {},
      key: json['key']?.toString() ?? '',
      label: json['label']?.toString() ?? '',
      type: OnboardingFieldType.fromJson(json['type']?.toString()),
      required: json['required'] == true,
      options: (json['options'] as List?)?.map((e) => e.toString()).toList() ?? const [],
      documentCategory: json['documentCategory']?.toString(),
      pattern: json['pattern']?.toString(),
      patternErrorMessage: json['patternErrorMessage']?.toString(),
      minLength: (json['minLength'] as num?)?.toInt(),
      maxLength: (json['maxLength'] as num?)?.toInt(),
    );
  }

  final String key;
  final String label;
  final OnboardingFieldType type;
  final bool required;
  final List<String> options;

  /// Display name per option code (SELECT options filled from config); empty when the server sent none.
  final Map<String, String> optionLabels;

  /// The text shown for option [code]: its label when one exists, else the code itself.
  String optionLabel(String code) => optionLabels[code] ?? code;
  final String? documentCategory;
  final String? pattern;
  final String? patternErrorMessage;
  final int? minLength;
  final int? maxLength;
}

class OnboardingSchemaStep {
  const OnboardingSchemaStep({required this.key, required this.title, required this.fields});

  factory OnboardingSchemaStep.fromJson(Map<String, dynamic> json) {
    final rawFields = json['fields'] as List? ?? const [];
    return OnboardingSchemaStep(
      key: json['key']?.toString() ?? '',
      title: json['title']?.toString() ?? '',
      fields: rawFields
          .whereType<Map>()
          .map((e) => OnboardingSchemaField.fromJson(Map<String, dynamic>.from(e)))
          .toList(),
    );
  }

  final String key;
  final String title;
  final List<OnboardingSchemaField> fields;
}

class OnboardingSchema {
  const OnboardingSchema({
    required this.id,
    required this.typeCode,
    required this.version,
    required this.status,
    required this.steps,
  });

  factory OnboardingSchema.fromJson(Map<String, dynamic> json) {
    final definition = json['definition'];
    final rawSteps = definition is Map ? (definition['steps'] as List? ?? const []) : const [];
    return OnboardingSchema(
      id: json['id']?.toString() ?? '',
      typeCode: json['typeCode']?.toString() ?? '',
      version: (json['version'] as num?)?.toInt() ?? 0,
      status: json['status']?.toString() ?? '',
      steps: rawSteps
          .whereType<Map>()
          .map((e) => OnboardingSchemaStep.fromJson(Map<String, dynamic>.from(e)))
          .toList(),
    );
  }

  final String id;
  final String typeCode;
  final int version;
  final String status;
  final List<OnboardingSchemaStep> steps;
}

/// Mirrors SubmissionResponse. `status` here is the submission lifecycle
/// (IN_PROGRESS/SUBMITTED/UNDER_REVIEW/APPROVED/REJECTED) — unrelated to
/// ResponseObject's own envelope-level `status` boolean.
class OnboardingSubmission {
  const OnboardingSubmission({
    required this.id,
    required this.typeCode,
    required this.schemaVersion,
    required this.subjectId,
    required this.status,
    required this.answers,
    this.rejectionReason,
    this.returnReason,
    this.reference,
  });

  factory OnboardingSubmission.fromJson(Map<String, dynamic> json) {
    final rawAnswers = json['answers'];
    return OnboardingSubmission(
      id: json['id']?.toString() ?? '',
      typeCode: json['typeCode']?.toString() ?? '',
      schemaVersion: (json['schemaVersion'] as num?)?.toInt() ?? 0,
      subjectId: json['subjectId']?.toString(),
      status: json['status']?.toString() ?? '',
      answers: rawAnswers is Map ? Map<String, dynamic>.from(rawAnswers) : <String, dynamic>{},
      rejectionReason: json['rejectionReason']?.toString(),
      returnReason: json['returnReason']?.toString(),
      reference: json['reference']?.toString(),
    );
  }

  final String id;
  final String typeCode;
  final int schemaVersion;
  final String? subjectId;
  final String status;
  final Map<String, dynamic> answers;
  final String? rejectionReason;

  /// What the applicant has to fix, while the status is NEEDS_CORRECTION (a reviewer sent the application back).
  final String? returnReason;

  /// The short reference the applicant can quote to support, e.g. DRV-2026-000042.
  final String? reference;
}
