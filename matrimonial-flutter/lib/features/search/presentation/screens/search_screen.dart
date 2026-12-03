import 'dart:async';

import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/empty_state.dart';
import '../../../../core/widgets/gradient_app_bar.dart';
import '../../../../core/widgets/shimmer_list.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../domain/search_models.dart';
import '../../providers/search_controller.dart';
import '../widgets/profile_result_card.dart';
import '../widgets/search_filter_sheet.dart';

class SearchScreen extends ConsumerStatefulWidget {
  const SearchScreen({super.key});

  @override
  ConsumerState<SearchScreen> createState() => _SearchScreenState();
}

class _SearchScreenState extends ConsumerState<SearchScreen> {
  final _nameController = TextEditingController();

  /// Typing shouldn't fire a request per keystroke; long enough to finish a
  /// name, short enough to still feel like search-as-you-type.
  static const _debounceDelay = Duration(milliseconds: 400);
  Timer? _debounce;

  @override
  void initState() {
    super.initState();
    Future.microtask(
      () => ref
          .read(searchControllerProvider.notifier)
          .search(const SearchFilters()),
    );
  }

  @override
  void dispose() {
    _debounce?.cancel();
    _nameController.dispose();
    super.dispose();
  }

  void _onNameChanged(String value) {
    // Rebuild straight away so the clear button tracks the field; the *search*
    // still waits for the debounce.
    setState(() {});
    _debounce?.cancel();
    _debounce = Timer(_debounceDelay, () {
      if (!mounted) return;
      final trimmed = value.trim();
      final filters = ref.read(searchControllerProvider).filters;
      ref
          .read(searchControllerProvider.notifier)
          .search(
            // Clearing the box must remove the filter entirely, not search for
            // an empty name.
            filters.copyWith(name: trimmed, clearName: trimmed.isEmpty),
          );
    });
  }

  void _clearName() {
    _nameController.clear();
    _debounce?.cancel();
    final filters = ref.read(searchControllerProvider).filters;
    ref
        .read(searchControllerProvider.notifier)
        .search(filters.copyWith(clearName: true));
  }

  Future<void> _openFilters() async {
    final current = ref.read(searchControllerProvider).filters;
    final result = await showModalBottomSheet<SearchFilters>(
      context: context,
      isScrollControlled: true,
      builder: (context) => SearchFilterSheet(initial: current),
    );
    if (result != null) {
      ref.read(searchControllerProvider.notifier).search(result);
    }
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(searchControllerProvider);
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);

    return Scaffold(
      backgroundColor: palette.background,
      appBar: GradientAppBar(
        title: l10n.searchTitle,
        actions: [
          IconButton(
            icon: const Icon(PhosphorIconsBold.slidersHorizontal),
            onPressed: _openFilters,
          ),
        ],
        bottom: PreferredSize(
          preferredSize: const Size.fromHeight(60),
          child: Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
            child: TextField(
              controller: _nameController,
              textInputAction: TextInputAction.search,
              onChanged: _onNameChanged,
              onSubmitted: (value) {
                _debounce?.cancel();
                _onNameChanged(value);
              },
              decoration: InputDecoration(
                hintText: l10n.searchByName,
                filled: true,
                fillColor: Colors.white,
                isDense: true,
                contentPadding: const EdgeInsets.symmetric(
                  horizontal: 14,
                  vertical: 12,
                ),
                prefixIcon: Icon(
                  PhosphorIconsBold.magnifyingGlass,
                  size: 18,
                  color: palette.textMuted,
                ),
                suffixIcon: _nameController.text.isEmpty
                    ? null
                    : IconButton(
                        icon: const Icon(PhosphorIconsBold.x, size: 16),
                        onPressed: _clearName,
                      ),
                border: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(14),
                  borderSide: BorderSide.none,
                ),
              ),
            ),
          ),
        ),
      ),
      body: Builder(
        builder: (context) {
          if (state.loading) {
            return const AppSkeletonList();
          }
          if (state.errorMessage != null && state.results.isEmpty) {
            return AppErrorState(
              message: state.errorMessage!,
              onRetry: () => ref
                  .read(searchControllerProvider.notifier)
                  .search(state.filters),
            );
          }
          if (state.results.isEmpty) {
            final name = state.filters.name;
            return AppEmptyState(
              icon: PhosphorIconsBold.magnifyingGlassMinus,
              title: l10n.searchNoProfilesFound,
              subtitle: name != null && name.isNotEmpty
                  ? l10n.searchNoMatchForName(name)
                  : l10n.searchTryWideningFilters,
            );
          }
          return RefreshIndicator(
            onRefresh: () => ref
                .read(searchControllerProvider.notifier)
                .search(state.filters),
            child: CustomScrollView(
              slivers: [
                SliverPadding(
                  padding: const EdgeInsets.all(16),
                  sliver: SliverGrid(
                    gridDelegate:
                        const SliverGridDelegateWithFixedCrossAxisCount(
                          crossAxisCount: 2,
                          mainAxisSpacing: 12,
                          crossAxisSpacing: 12,
                          childAspectRatio: 0.8,
                        ),
                    delegate: SliverChildBuilderDelegate((context, index) {
                      final result = state.results[index];
                      return ProfileResultCard(
                        profileId: result.profileId,
                        fullName: result.fullName,
                        age: result.age,
                        city: result.city,
                        state: result.state,
                        community: result.community,
                        photoId: result.primaryPhotoId,
                      );
                    }, childCount: state.results.length),
                  ),
                ),
                SliverToBoxAdapter(
                  child: Padding(
                    padding: const EdgeInsets.only(bottom: 24),
                    child: Center(
                      child: state.canLoadMore
                          ? (state.loadingMore
                                ? const Padding(
                                    padding: EdgeInsets.all(16),
                                    child: CircularProgressIndicator(),
                                  )
                                : TextButton(
                                    onPressed: () => ref
                                        .read(searchControllerProvider.notifier)
                                        .loadMore(),
                                    child: Text(l10n.searchLoadMore),
                                  ))
                          : const SizedBox.shrink(),
                    ),
                  ),
                ),
              ],
            ),
          );
        },
      ),
    );
  }
}
