import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_content_surface.dart';
import '../../../../core/widgets/app_screen_header.dart';

class TermsConditionsScreen extends StatelessWidget {
  const TermsConditionsScreen({super.key});

  static const _sections = [
    (
      '1. Using rider',
      'You must provide accurate account and booking information, keep your '
          'login credentials secure, and use the platform only for lawful '
          'travel purposes. You are responsible for activity completed through '
          'your account.',
    ),
    (
      '2. Transport services',
      'BEST RIDE provides a technology platform that helps customers request '
          'rides and access journey services. Availability, pickup time, route '
          'and arrival estimates can change because of traffic, weather, '
          'local restrictions or other conditions.',
    ),
    (
      '3. Fares and payments',
      'The estimated fare is shown before confirmation where available. The '
          'final amount may include distance, time, waiting charges, tolls, '
          'taxes, parking, cancellation charges, discounts and other clearly '
          'disclosed fees. You authorize BEST RIDE and its payment partners to '
          'process the selected payment method.',
    ),
    (
      '4. Cancellations and refunds',
      'A cancellation fee may apply after a driver has accepted a request or '
          'started travelling toward the pickup point. Refund eligibility '
          'depends on the booking status, payment method and reason for the '
          'request. Approved refunds are returned through the original payment '
          'method or BEST RIDE wallet, subject to processing timelines.',
    ),
    (
      '5. Safety and conduct',
      'Customers and service providers must behave respectfully and must not '
          'harass, threaten, discriminate against, damage property or create an '
          'unsafe journey. Follow applicable seat-belt, passenger-capacity and '
          'local transport rules. Contact emergency services immediately when '
          'there is an urgent safety risk.',
    ),
    (
      '6. Lost items and support',
      'BEST RIDE may help connect you with a driver regarding a lost item but '
          'cannot guarantee recovery. Do not share sensitive financial or '
          'identity information while coordinating a return. Additional return '
          'or delivery charges may apply.',
    ),
    (
      '7. Account restrictions',
      'We may temporarily restrict or permanently close accounts involved in '
          'fraud, payment abuse, unsafe conduct, repeated policy violations or '
          'misuse of the platform. Where appropriate, we will provide notice '
          'and a way to contact support.',
    ),
    (
      '8. Privacy and communications',
      'Personal data is handled according to the BEST RIDE Privacy Policy. You '
          'may receive essential booking, payment, safety and account messages. '
          'Promotional communication preferences can be managed from your '
          'profile where supported.',
    ),
    (
      '9. Service availability',
      'BEST RIDE services are provided on an availability basis. We do not '
          'guarantee uninterrupted access or a specific driver, vehicle '
          'or journey outcome. Nothing in these terms limits rights '
          'that cannot legally be excluded.',
    ),
    (
      '10. Changes and contact',
      'We may update these terms to reflect changes in services, safety '
          'standards or applicable law. Material updates will be communicated '
          'through the app or another appropriate channel. Questions may be '
          'sent to contact@bestride.in.',
    ),
  ];

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          const AppScreenHeader(
            title: 'Terms & Conditions',
            subtitle: 'Your agreement with rider',
          ),
          Expanded(
            child: AppContentSurface(
              child: ListView(
                padding: const EdgeInsets.fromLTRB(20, 22, 20, 36),
                children: [
                  Container(
                    padding: const EdgeInsets.all(20),
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        colors: [palette.primaryDark, palette.primary],
                        begin: Alignment.topLeft,
                        end: Alignment.bottomRight,
                      ),
                      borderRadius: BorderRadius.circular(24),
                    ),
                    child: Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Container(
                          width: 52,
                          height: 52,
                          decoration: BoxDecoration(
                            color:
                                palette.textOnPrimary.withValues(alpha: 0.14),
                            borderRadius: BorderRadius.circular(16),
                          ),
                          child: Icon(
                            Icons.gavel_rounded,
                            color: palette.accent,
                            size: 28,
                          ),
                        ),
                        const SizedBox(width: 14),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                'BEST RIDE Service Agreement',
                                style: TextStyle(
                                  color: palette.textOnPrimary,
                                  fontSize: 18,
                                  fontWeight: FontWeight.w900,
                                ),
                              ),
                              const SizedBox(height: 6),
                              Text(
                                'Effective June 20, 2026  •  Version 1.0',
                                style: TextStyle(
                                  color: palette.textOnPrimary
                                      .withValues(alpha: 0.76),
                                  fontSize: 12,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 18),
                  Text(
                    'Please read these terms before using rider. By creating '
                    'an account or requesting a service, you agree to these '
                    'terms and the policies referenced in them.',
                    style: TextStyle(
                      color: palette.textSecondary,
                      fontSize: 14,
                      height: 1.55,
                    ),
                  ),
                  const SizedBox(height: 22),
                  for (final section in _sections) ...[
                    _TermsSection(title: section.$1, body: section.$2),
                    const SizedBox(height: 12),
                  ],
                  Container(
                    padding: const EdgeInsets.all(18),
                    decoration: BoxDecoration(
                      color: palette.primarySoft,
                      borderRadius: BorderRadius.circular(20),
                      border: Border.all(
                        color: palette.primary.withValues(alpha: 0.18),
                      ),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Need clarification?',
                          style: TextStyle(
                            color: palette.textPrimary,
                            fontSize: 16,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        const SizedBox(height: 5),
                        Text(
                          'Our support team can help with bookings, payments, '
                          'refunds and account questions.',
                          style: TextStyle(
                            color: palette.textSecondary,
                            fontSize: 13,
                            height: 1.4,
                          ),
                        ),
                        const SizedBox(height: 14),
                        SizedBox(
                          width: double.infinity,
                          child: FilledButton.icon(
                            onPressed: () => context.push('/contact-us'),
                            icon: const Icon(Icons.support_agent_rounded),
                            label: const Text('Contact rider support'),
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _TermsSection extends StatelessWidget {
  const _TermsSection({required this.title, required this.body});

  final String title;
  final String body;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: TextStyle(
              color: palette.textPrimary,
              fontSize: 15,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(height: 8),
          Text(
            body,
            style: TextStyle(
              color: palette.textSecondary,
              fontSize: 13,
              height: 1.55,
            ),
          ),
        ],
      ),
    );
  }
}
