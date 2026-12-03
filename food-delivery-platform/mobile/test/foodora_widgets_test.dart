import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:food_delivery_customer/core/theme/app_theme.dart';
import 'package:food_delivery_customer/features/auth/presentation/onboarding_screen.dart';
import 'package:food_delivery_customer/shared/widgets/food_image.dart';
import 'package:food_delivery_customer/shared/models/cart_models.dart';

void main() {
  testWidgets('malformed base64 displays a fallback instead of throwing', (
    tester,
  ) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(body: FoodImage('data:image/png;base64,invalid!')),
      ),
    );
    expect(find.byIcon(Icons.restaurant_rounded), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('onboarding fits a small phone and reaches completion', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(320, 640);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    var completed = false;
    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light,
        home: OnboardingScreen(
          onComplete: () async {
            completed = true;
          },
        ),
      ),
    );
    for (var i = 0; i < 2; i++) {
      await tester.tap(find.text('Next'));
      await tester.pumpAndSettle();
    }
    await tester.tap(find.text('Get started'));
    await tester.pump();
    expect(completed, isTrue);
    expect(tester.takeException(), isNull);
  });

  test('older order items remain readable without an image reference', () {
    final item = CartItemModel.fromJson({
      'foodItemId': 'food',
      'foodName': 'Biryani',
      'quantity': 1,
      'unitPrice': 200,
      'itemTotal': 200,
    });
    expect(item.imageUrl, isEmpty);
  });
}
