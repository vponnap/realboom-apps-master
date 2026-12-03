/// Money and distance formatting for the booking screens, matching how the
/// rest of the flow already shows fares (rupee sign, whole rupees). A [Money]
/// field is passed as its `.value`.
library;

/// A fare amount as shown everywhere in the booking flow, e.g. `₹49`.
String formatFare(num amount) => '₹${amount.toStringAsFixed(0)}';

/// A distance in km with one decimal, e.g. `3.2`.
String formatKm(double km) => km.toStringAsFixed(1);
