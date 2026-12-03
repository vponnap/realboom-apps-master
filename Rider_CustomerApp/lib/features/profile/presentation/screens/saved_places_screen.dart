import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../cab_booking/data/booking_repository.dart';

class SavedPlacesScreen extends ConsumerStatefulWidget {
  const SavedPlacesScreen({super.key});

  @override
  ConsumerState<SavedPlacesScreen> createState() => _SavedPlacesScreenState();
}

class _SavedPlacesScreenState extends ConsumerState<SavedPlacesScreen> {
  String userId = '';
  bool loading = true;
  List<Map<String, dynamic>> places = const [];

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => loading = true);
    try {
      userId = await ref.read(secureStorageProvider).getUserId() ?? '';
      places = userId.isEmpty
          ? const []
          : await ref.read(bookingRepositoryProvider).fetchSavedPlaces(userId);
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Future<void> _addPlace() async {
    final label = TextEditingController();
    final address = TextEditingController();
    final save = await showDialog<bool>(
          context: context,
          builder: (dialogContext) => AlertDialog(
            title: const Text('Add saved place'),
            content: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(
                  controller: label,
                  textCapitalization: TextCapitalization.words,
                  decoration: const InputDecoration(labelText: 'Label'),
                ),
                const SizedBox(height: 12),
                TextField(
                  controller: address,
                  textCapitalization: TextCapitalization.sentences,
                  decoration: const InputDecoration(labelText: 'Address'),
                ),
              ],
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(dialogContext, false),
                child: const Text('Cancel'),
              ),
              FilledButton(
                onPressed: () => Navigator.pop(dialogContext, true),
                child: const Text('Save'),
              ),
            ],
          ),
        ) ??
        false;
    if (!save ||
        label.text.trim().isEmpty ||
        address.text.trim().isEmpty ||
        userId.isEmpty) {
      label.dispose();
      address.dispose();
      return;
    }
    try {
      await ref.read(bookingRepositoryProvider).savePlace(
            userId: userId,
            label: label.text.trim(),
            address: address.text.trim(),
          );
      await _load();
    } finally {
      label.dispose();
      address.dispose();
    }
  }

  Future<void> _delete(String label) async {
    await ref.read(bookingRepositoryProvider).deleteSavedPlace(
          userId: userId,
          label: label,
        );
    await _load();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: context.palette.background,
      floatingActionButton: FloatingActionButton.extended(
        onPressed: loading ? null : _addPlace,
        icon: const Icon(Icons.add_location_alt_rounded),
        label: const Text('Add place'),
      ),
      body: Column(
        children: [
          const AppScreenHeader(
            title: 'Saved Places',
            subtitle: 'Manage frequently used pickup and drop locations',
          ),
          Expanded(
            child: loading
                ? const AppLoadingState(label: 'Loading saved places...')
                : RefreshIndicator(
                    onRefresh: _load,
                    child: places.isEmpty
                        ? ListView(
                            children: const [
                              SizedBox(height: 100),
                              Icon(Icons.bookmark_outline_rounded, size: 64),
                              SizedBox(height: 12),
                              Center(child: Text('No saved places yet')),
                            ],
                          )
                        : ListView.separated(
                            padding: const EdgeInsets.all(16),
                            itemCount: places.length,
                            separatorBuilder: (_, __) =>
                                const SizedBox(height: 10),
                            itemBuilder: (context, index) {
                              final place = places[index];
                              final label =
                                  place['label']?.toString() ?? 'Saved place';
                              return Card(
                                child: ListTile(
                                  leading:
                                      const Icon(Icons.location_on_rounded),
                                  title: Text(label),
                                  subtitle:
                                      Text(place['address']?.toString() ?? ''),
                                  trailing: IconButton(
                                    tooltip: 'Delete',
                                    onPressed: () => _delete(label),
                                    icon: Icon(
                                      Icons.delete_outline_rounded,
                                      color: context.palette.error,
                                    ),
                                  ),
                                ),
                              );
                            },
                          ),
                  ),
          ),
        ],
      ),
    );
  }
}
