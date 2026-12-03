import 'package:flutter/material.dart';

/// One entry of the home drawer menu.
class HomeMenuItem {
  const HomeMenuItem(this.section, this.label, this.icon, this.route);
  final String section;
  final String label;
  final IconData icon;
  final String route;
}

/// Shell tabs: the drawer switches to them with `go` instead of pushing a page.
const Set<String> kHomeShellRoutes = {'/home', '/bookings', '/support', '/profile'};

const String kDeleteAccountRoute = '/delete-account';
const String kHomeDefaultProfileName = 'BEST RIDE Customer';

/// The home drawer, grouped by section in this order.
const List<HomeMenuItem> kHomeMenuItems = [
  HomeMenuItem('Ride Services', 'Book a Ride', Icons.local_taxi_rounded, '/place-search?mode=drop&new=1'),
  HomeMenuItem(
    'Ride Services',
    'Bookings',
    Icons.receipt_long_rounded,
    '/bookings',
  ),
  HomeMenuItem('Ride Services', 'My Trips', Icons.route_rounded, '/my-trips'),
  HomeMenuItem('Payments & Benefits', 'Offers', Icons.local_offer_rounded, '/offers'),
  HomeMenuItem(
    'Payments & Benefits',
    'Wallet',
    Icons.account_balance_wallet_rounded,
    '/wallet',
  ),
  HomeMenuItem(
    'Payments & Benefits',
    'Add Money',
    Icons.add_card_rounded,
    '/add-money',
  ),
  HomeMenuItem(
    'Payments & Benefits',
    'Corporate Account',
    Icons.business_rounded,
    '/corporate-account',
  ),
  HomeMenuItem('Safety', 'Saved Places', Icons.bookmark_rounded, '/saved-places'),
  HomeMenuItem(
    'Safety',
    'Trusted Contacts',
    Icons.group_rounded,
    '/trusted-contacts',
  ),
  HomeMenuItem('Safety', 'Safety Center', Icons.shield_rounded, '/safety'),
  HomeMenuItem(
    'Support',
    'Notifications',
    Icons.notifications_rounded,
    '/notifications',
  ),
  HomeMenuItem(
    'Support',
    'Help & Support',
    Icons.support_agent_rounded,
    '/support',
  ),
  HomeMenuItem('Support', 'FAQs', Icons.help_outline_rounded, '/faq'),
  HomeMenuItem(
    'Support',
    'Contact Us',
    Icons.contact_support_rounded,
    '/contact-us',
  ),
  HomeMenuItem('Account', 'Profile', Icons.person_rounded, '/profile'),
  HomeMenuItem(
    'Account',
    'Profile Details',
    Icons.account_circle_rounded,
    '/profile-detail',
  ),
  HomeMenuItem('Account', 'Edit Profile', Icons.manage_accounts_rounded, '/edit-profile'),
  HomeMenuItem('Account', 'Privacy Policy', Icons.lock_rounded, '/privacy'),
  HomeMenuItem('Account', 'Terms & Conditions', Icons.description_rounded, '/terms'),
  HomeMenuItem(
    'Account',
    'Delete Account',
    Icons.delete_forever_rounded,
    '/delete-account',
  ),
];

/// Home screen split (contract 9.3, home redesign): the map takes the top 55% of the screen, the booking panel
/// (search field, recents, highlights) the rest.
abstract final class HomeLayout {
  static const int mapFlex = 55;
  static const int panelFlex = 45;

  /// Drop recents listed under the search field (the limit the recents store keeps, contract 9.2).
  static const int recentDropCount = 3;

  /// The fixed centre pin: its label sits above it and the whole stack is lifted so the pin's tip is on the map
  /// centre (the point that becomes the pickup).
  static const double pinSize = 44;
  static const double pinLabelHeight = 26;
  static const double pinLabelGap = 2;
  static const double pinLift = pinSize + pinLabelHeight + pinLabelGap;

  /// Space between the bottom of the map and the pickup pill; the my-location button sits above the pill.
  static const double pillBottom = 22;
  static const double myLocationBottom = 78;
  static const double topButtonsInset = 10;
  static const double sideInset = 14;

  static const double panelRadius = 24;
  static const double highlightHeight = 104;
  static const double highlightViewport = 0.88;
}

/// Map behaviour of the home pickup pin.
abstract final class HomeMapConfig {
  /// A map stop closer than this to the current pickup is not a new pickup (e.g. the map re-centring itself).
  static const double samePickupMeters = 15;
}

/// The highlights strip under the recents.
abstract final class HomeHighlightConfig {
  static const Duration autoScrollInterval = Duration(seconds: 4);
  static const Duration pageAnimation = Duration(milliseconds: 600);

  /// `audience` of the Rider_ConfigService public banners this app asks for.
  static const String bannerAudience = 'CUSTOMER';
}

/// Home text (the app has no i18n, so user-visible text lives here).
abstract final class HomeStrings {
  static const String pickupPoint = 'Pickup point';
  static const String whereToGo = 'Where do you want to go?';
  static const String recentDrops = 'Recent';
  static const String addFavorite = 'Save as favorite';
  static const String removeFavorite = 'Remove from favorites';
  static const String favoriteSaved = 'Saved to your places';
  static const String favoriteRemoved = 'Removed from your places';
  static const String highlights = 'For you';
  static const String viewProfile = 'View profile';
  static const String logout = 'Logout';
}

/// In-app routes a highlight card may open (built-in cards and server banners alike); any other link does nothing.
abstract final class HomeHighlightRoutes {
  static const String wallet = '/wallet';
  static const String safety = '/safety';
  static const String offers = '/offers';

  static const Set<String> allowed = {wallet, safety, offers};

  /// [link] when it is one of [allowed] (query/fragment ignored), else null.
  static String? resolve(String? link) {
    final path = Uri.tryParse(link?.trim() ?? '')?.path;
    return path != null && allowed.contains(path) ? path : null;
  }
}

/// One card of the highlights strip: a server banner or a built-in promotion.
class HomeHighlight {
  const HomeHighlight(
      {required this.title, this.subtitle, this.icon = Icons.campaign_rounded, this.imageUrl, this.route});

  final String title;
  final String? subtitle;
  final IconData icon;

  /// Image of a server banner; built-in cards have none (they show [icon]).
  final String? imageUrl;

  /// In-app route opened on tap (one of [HomeHighlightRoutes.allowed]); null = the card only informs.
  final String? route;
}

/// Shown when Rider_ConfigService has no banners or cannot be reached. No referral screen exists yet, so that card
/// does not navigate.
const List<HomeHighlight> kHomeBuiltInHighlights = [
  HomeHighlight(
    title: 'Ride with Best Ride',
    subtitle: 'Safe, verified drivers',
    icon: Icons.verified_user_rounded,
  ),
  HomeHighlight(
    title: 'Pay with Realboom Wallet',
    subtitle: 'Cashback across apps',
    icon: Icons.account_balance_wallet_rounded,
    route: HomeHighlightRoutes.wallet,
  ),
  HomeHighlight(
    title: 'Refer friends & earn',
    subtitle: 'Invite friends to ride with us',
    icon: Icons.card_giftcard_rounded,
  ),
  HomeHighlight(
    title: 'Safety first',
    subtitle: 'Share your trip live',
    icon: Icons.shield_rounded,
    route: HomeHighlightRoutes.safety,
  ),
];
