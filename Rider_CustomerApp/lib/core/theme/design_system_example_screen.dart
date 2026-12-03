import 'package:flutter/material.dart';

import 'app_theme.dart';
import 'component_themes/card_theme.dart';

class DesignSystemExampleScreen extends StatelessWidget {
  const DesignSystemExampleScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    final cards = Theme.of(context).extension<riderComponentColors>()!;

    return Scaffold(
      appBar: AppBar(title: Text('BEST RIDE Design System')),
      body: ListView(
        padding: AppSpacing.screenPadding.copyWith(top: AppSpacing.md),
        children: [
          Text('New Delhi Railway Station', style: Theme.of(context).textTheme.displaySmall),
          const SizedBox(height: AppSpacing.sm),
          Text(
            'Trusted station pickup with live driver tracking.',
            style: Theme.of(context).textTheme.bodyLarge,
          ),
          const SizedBox(height: AppSpacing.lg),
          Container(
            padding: AppSpacing.cardPadding,
            decoration: BoxDecoration(
              color: cards.stationCard,
              borderRadius: AppRadius.card,
            ),
            child: Row(
              children: [
                Icon(Icons.train_rounded, color: colors.primary, size: 32),
                const SizedBox(width: AppSpacing.md),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Platform 1 pickup',
                        style: Theme.of(context).textTheme.titleMedium,
                      ),
                      Text(
                        'Driver arrives in 6 minutes',
                        style: context.railTypography.eta,
                      ),
                    ],
                  ),
                ),
                Text('₹245', style: context.railTypography.farePrice),
              ],
            ),
          ),
          const SizedBox(height: AppSpacing.md),
          TextField(
            decoration: const InputDecoration(
              labelText: 'Destination',
              hintText: 'Where are you going?',
              prefixIcon: Icon(Icons.location_on_outlined),
            ),
          ),
          const SizedBox(height: AppSpacing.md),
          FilledButton.icon(
            onPressed: () {},
            icon: Icon(Icons.local_taxi_rounded),
            label: Text('Book rider'),
          ),
          const SizedBox(height: AppSpacing.sm),
          OutlinedButton(
            onPressed: () {},
            child: Text('Schedule for later'),
          ),
          const SizedBox(height: AppSpacing.lg),
          Wrap(
            spacing: AppSpacing.sm,
            runSpacing: AppSpacing.sm,
            children: const [
              Chip(label: Text('AC')),
              Chip(label: Text('4 seats')),
              Chip(label: Text('Top rated')),
            ],
          ),
        ],
      ),
    );
  }
}
