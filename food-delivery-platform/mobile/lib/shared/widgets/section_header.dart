import 'package:flutter/material.dart';

/// "Title ... See all" row used to head off horizontal/vertical list
/// sections throughout Home, Restaurant listing, Orders, etc.
class SectionHeader extends StatelessWidget {
  const SectionHeader(
    this.title, {
    this.actionLabel = 'See all',
    this.onAction,
    this.padding = const EdgeInsets.only(top: 20, bottom: 12),
    super.key,
  });

  final String title;
  final String actionLabel;
  final VoidCallback? onAction;
  final EdgeInsetsGeometry padding;

  @override
  Widget build(BuildContext context) => Padding(
    padding: padding,
    child: Row(
      children: [
        Expanded(
          child: Text(title, style: Theme.of(context).textTheme.titleLarge),
        ),
        if (onAction != null)
          TextButton(onPressed: onAction, child: Text(actionLabel)),
      ],
    ),
  );
}
