import 'package:flutter/material.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/screenshot_ui.dart';

class FaqScreen extends StatefulWidget {
  const FaqScreen({super.key});

  @override
  State<FaqScreen> createState() => _FaqScreenState();
}

class _FaqScreenState extends State<FaqScreen> {
  int _expanded = 0;

  static const _items = [
    ('How do I cancel a ride?', 'Go to your booking and tap Cancel.'),
    ('How do I book a ride?', 'Choose pickup, drop and a vehicle, then confirm.'),
    ('How are ride fares calculated?', 'Fares use distance, time and applicable fees.'),
    ('What payment methods are accepted?', 'Cash, UPI, cards and BEST RIDE wallet.'),
    ('How do I apply a coupon code?', 'Apply it on the ride confirmation screen.'),
    ('How do I get a receipt for my ride?', 'Open Bookings and select the completed ride.'),
    ('What should I do if I left an item in the cab?', 'Open Support and choose Lost item.'),
    ('How do I rate my driver?', 'Rate the driver after completing your ride.'),
  ];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: context.palette.background,
      body: SafeArea(
        child: Column(
          children: [
            const Padding(
              padding: EdgeInsets.symmetric(horizontal: 20),
              child: ScreenshotPageHeader(title: "FAQ's"),
            ),
            Expanded(
              child: ListView.separated(
                padding: const EdgeInsets.fromLTRB(22, 8, 22, 32),
                itemCount: _items.length,
                separatorBuilder: (_, __) => const SizedBox(height: 16),
                itemBuilder: (context, index) {
                  final item = _items[index];
                  final open = index == _expanded;
                  return InkWell(
                    onTap: () => setState(() => _expanded = open ? -1 : index),
                    borderRadius: BorderRadius.circular(18),
                    child: AnimatedContainer(
                      duration: const Duration(milliseconds: 180),
                      padding: const EdgeInsets.all(20),
                      decoration: BoxDecoration(
                        color: AppColors.white,
                        borderRadius: BorderRadius.circular(18),
                        border: Border.all(
                          color: open
                              ? AppColors.accent.withValues(alpha: 0.45)
                              : AppColors.uiFFE8E8E8,
                        ),
                      ),
                      child: Column(
                        children: [
                          Row(
                            children: [
                              Expanded(
                                child: Text(
                                  item.$1,
                                  style: TextStyle(
                                    fontSize: 15,
                                    fontWeight: FontWeight.w500,
                                    color: AppColors.black,
                                  ),
                                ),
                              ),
                              Icon(
                                open
                                    ? Icons.keyboard_arrow_up_rounded
                                    : Icons.keyboard_arrow_down_rounded,
                                color: open
                                    ? AppColors.accent
                                    : AppColors.uiFF5F666D,
                              ),
                            ],
                          ),
                          if (open) ...[
                            const SizedBox(height: 18),
                            Align(
                              alignment: Alignment.centerLeft,
                              child: Text(
                                item.$2,
                                style: TextStyle(
                                  color: AppColors.uiFF686868,
                                  fontSize: 13,
                                ),
                              ),
                            ),
                          ],
                        ],
                      ),
                    ),
                  );
                },
              ),
            ),
          ],
        ),
      ),
    );
  }
}
