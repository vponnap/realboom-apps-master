import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../shared/widgets/address_card.dart';
import '../../location/presentation/location_picker_screen.dart';

class AddressesScreen extends ConsumerStatefulWidget {
  const AddressesScreen({this.openAddOnStart = false, super.key});
  final bool openAddOnStart;
  @override
  ConsumerState<AddressesScreen> createState() => _AddressesScreenState();
}

class _AddressesScreenState extends ConsumerState<AddressesScreen> {
  bool loading = true;
  List<Map<String, dynamic>> values = [];
  @override
  void initState() {
    super.initState();
    load();
    if (widget.openAddOnStart) {
      WidgetsBinding.instance.addPostFrameCallback((_) async {
        await add();
        if (mounted) Navigator.pop(context, true);
      });
    }
  }

  Future<void> load() async {
    setState(() => loading = true);
    values = await ref.read(appRepositoryProvider).addresses();
    if (mounted) setState(() => loading = false);
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('My addresses')),
    floatingActionButton: FloatingActionButton.extended(
      onPressed: add,
      icon: const Icon(Icons.add),
      label: const Text('Add address'),
    ),
    body:
        loading
            ? const Center(child: CircularProgressIndicator())
            : RefreshIndicator(
              onRefresh: load,
              child: ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  if (values.isEmpty)
                    Padding(
                      padding: const EdgeInsets.only(top: 140),
                      child: Center(
                        child: Column(
                          children: [
                            Container(
                              width: 84,
                              height: 84,
                              decoration: const BoxDecoration(
                                color: AppColors.primaryLight,
                                shape: BoxShape.circle,
                              ),
                              child: const Icon(
                                Icons.location_off_outlined,
                                size: 42,
                                color: AppColors.primary,
                              ),
                            ),
                            const SizedBox(height: 18),
                            Text(
                              'No saved addresses',
                              style: Theme.of(context).textTheme.titleLarge,
                            ),
                            const SizedBox(height: 8),
                            const Text(
                              'Add a home, work or other delivery location.',
                              style: TextStyle(color: AppColors.textSecondary),
                            ),
                          ],
                        ),
                      ),
                    ),
                  for (final a in values) AddressCard(address: a),
                ],
              ),
            ),
  );
  Future<void> add() async {
    final location = await Navigator.push<Map<String, dynamic>>(
      context,
      MaterialPageRoute(builder: (_) => const LocationPickerScreen()),
    );
    if (location == null || !mounted) return;
    final house = TextEditingController(),
        street = TextEditingController(),
        area = TextEditingController(),
        city = TextEditingController(text: location['city']?.toString() ?? ''),
        state = TextEditingController(
          text: location['state']?.toString() ?? '',
        ),
        postal = TextEditingController();
    final saved = await showDialog<bool>(
      context: context,
      builder:
          (context) => AlertDialog(
            title: const Text('Add delivery address'),
            content: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  for (final field in [
                    (house, 'House number'),
                    (street, 'Street'),
                    (area, 'Area'),
                    (city, 'City'),
                    (state, 'State'),
                    (postal, 'Postal code'),
                  ])
                    Padding(
                      padding: const EdgeInsets.only(bottom: 10),
                      child: TextField(
                        controller: field.$1,
                        decoration: InputDecoration(labelText: field.$2),
                      ),
                    ),
                ],
              ),
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(context, false),
                child: const Text('Cancel'),
              ),
              FilledButton(
                onPressed: () async {
                  await ref.read(appRepositoryProvider).createAddress({
                    'addressType': 'HOME',
                    'houseNumber': house.text,
                    'street': street.text,
                    'area': area.text,
                    'city': city.text,
                    'state': state.text,
                    'country': location['country']?.toString() ?? 'India',
                    'postalCode': postal.text,
                    'latitude': location['latitude'],
                    'longitude': location['longitude'],
                  });
                  if (context.mounted) Navigator.pop(context, true);
                },
                child: const Text('Save'),
              ),
            ],
          ),
    );
    house.dispose();
    street.dispose();
    area.dispose();
    city.dispose();
    state.dispose();
    postal.dispose();
    if (saved == true) load();
  }
}
