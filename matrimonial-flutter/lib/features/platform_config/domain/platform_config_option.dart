enum PlatformConfigCategory {
  community,
  religion,
  education,
  profession,
  motherTongue,
  country,
  state,
  city,
}

extension PlatformConfigCategoryX on PlatformConfigCategory {
  String get apiValue => switch (this) {
    PlatformConfigCategory.community => 'COMMUNITY',
    PlatformConfigCategory.religion => 'RELIGION',
    PlatformConfigCategory.education => 'EDUCATION',
    PlatformConfigCategory.profession => 'PROFESSION',
    PlatformConfigCategory.motherTongue => 'MOTHER_TONGUE',
    PlatformConfigCategory.country => 'COUNTRY',
    PlatformConfigCategory.state => 'STATE',
    PlatformConfigCategory.city => 'CITY',
  };
}

/// `PlatformConfigOptionResponse` — advisory autocomplete data only; the
/// underlying profile field stays free text and never enforces membership
/// in this list.
class PlatformConfigOption {
  const PlatformConfigOption({
    required this.id,
    required this.category,
    required this.value,
    required this.active,
    required this.displayOrder,
    this.parentValue,
  });

  final String id;
  final String category;
  final String value;
  final bool active;
  final int displayOrder;

  /// What this value sits under: a city's state, a state's country; null for a flat list.
  final String? parentValue;

  factory PlatformConfigOption.fromJson(Map<String, dynamic> json) {
    return PlatformConfigOption(
      id: json['id'] as String,
      category: json['category'] as String,
      value: json['value'] as String,
      active: json['active'] as bool? ?? true,
      displayOrder: (json['displayOrder'] as num?)?.toInt() ?? 0,
      parentValue: json['parentValue'] as String?,
    );
  }
}
