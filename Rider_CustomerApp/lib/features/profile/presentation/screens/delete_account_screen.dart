import 'package:flutter/material.dart';
import 'package:rider_customerapp/core/theme/app_colors.dart';

import '../../../../core/widgets/phone_country_picker.dart';
import '../../../../core/widgets/screenshot_ui.dart';

class DeleteAccountScreen extends StatefulWidget {
  const DeleteAccountScreen({super.key});

  @override
  State<DeleteAccountScreen> createState() => _DeleteAccountScreenState();
}

class _DeleteAccountScreenState extends State<DeleteAccountScreen> {
  final reason = TextEditingController();
  final mobile = PhoneFieldController();

  @override
  void dispose() {
    reason.dispose();
    mobile.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.white,
      body: SafeArea(
        child: Column(
          children: [
            const Padding(
              padding: EdgeInsets.symmetric(horizontal: 20),
              child: ScreenshotPageHeader(title: 'Delete Your Account'),
            ),
            Expanded(
              child: ListView(
                padding: const EdgeInsets.fromLTRB(44, 10, 44, 32),
                children: [
                  Container(
                    height: 310,
                    decoration: BoxDecoration(
                      color: AppColors.uiFFFFEAF2,
                      borderRadius: BorderRadius.circular(4),
                    ),
                    child: const Stack(
                      alignment: Alignment.center,
                      children: [
                        Icon(Icons.directions_car_rounded,
                            size: 140, color: AppColors.uiFF2E2340),
                        Positioned(
                          right: 26,
                          top: 36,
                          child: Icon(Icons.delete_forever_rounded,
                              size: 80, color: AppColors.uiFFC74779),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 64),
                  Text(
                    'Are you sure you want to delete your account?\n'
                    'This action is irreversible and will permanently\n'
                    'remove all your data, including your ride history\n'
                    'and personal information.',
                    style: TextStyle(
                      fontSize: 16,
                      height: 1.55,
                      color: AppColors.uiFF4A4A4A,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(height: 40),
                  TextField(
                    controller: reason,
                    minLines: 4,
                    maxLines: 6,
                    decoration: const InputDecoration(
                      hintText:
                          "Please let us know why you're leaving\n(optional)",
                    ),
                  ),
                  const SizedBox(height: 34),
                  Text(
                    'To proceed with the deletion, please confirm your\n'
                    'Mobile Number.',
                    style: TextStyle(
                      fontSize: 16,
                      height: 1.5,
                      fontWeight: FontWeight.w600,
                      color: AppColors.uiFF4A4A4A,
                    ),
                  ),
                  const SizedBox(height: 18),
                  PhoneNumberField(
                    controller: mobile,
                    onChanged: (_) => setState(() {}),
                    decoration: const InputDecoration(
                      hintText: 'Enter mobile number',
                    ),
                  ),
                  const SizedBox(height: 28),
                  Text(
                    'By clicking "Delete My Account," you\n'
                    'acknowledge that all your data will be\n'
                    'permanently removed and cannot be recovered.',
                    style: TextStyle(
                      fontSize: 15,
                      height: 1.5,
                      color: AppColors.uiFF4A4A4A,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(height: 28),
                  ScreenshotPrimaryButton(
                    label: 'Delete My Account',
                    onPressed: mobile.isValid ? () {} : null,
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
