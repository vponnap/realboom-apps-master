import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/theme/theme_controller.dart';
import '../../../../core/widgets/app_content_surface.dart';
import '../../../../core/widgets/app_screen_header.dart';

class AppearanceScreen extends ConsumerStatefulWidget {
  const AppearanceScreen({super.key});

  @override
  ConsumerState<AppearanceScreen> createState() => _AppearanceScreenState();
}

class _AppearanceScreenState extends ConsumerState<AppearanceScreen> {
  final _lightPrimary = TextEditingController();
  final _lightSecondary = TextEditingController();
  final _lightAccent = TextEditingController();
  final _darkPrimary = TextEditingController();
  final _darkSecondary = TextEditingController();
  final _darkAccent = TextEditingController();
  bool _initialized = false;

  @override
  void dispose() {
    for (final controller in [
      _lightPrimary,
      _lightSecondary,
      _lightAccent,
      _darkPrimary,
      _darkSecondary,
      _darkAccent,
    ]) {
      controller.dispose();
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final settings = ref.watch(themeSettingsProvider);
    if (!_initialized) {
      _initialized = true;
      _setControllers(settings);
    }

    final palette = context.palette;
    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          const AppScreenHeader(
            title: 'Appearance',
            subtitle: 'Personalize how rider looks',
          ),
          Expanded(
            child: AppContentSurface(
              child: ListView(
                padding: const EdgeInsets.fromLTRB(20, 22, 20, 36),
                children: [
                  _AppearanceIntro(settings: settings),
                  const SizedBox(height: 22),
                  _SettingsCard(
                    title: 'Display mode',
                    subtitle: 'Choose how the app adapts to your device.',
                    icon: Icons.brightness_6_rounded,
                    child: SegmentedButton<ThemeMode>(
                      showSelectedIcon: false,
                      segments: const [
                        ButtonSegment(
                          value: ThemeMode.system,
                          icon: Icon(Icons.settings_suggest_outlined),
                          label: Text('System'),
                        ),
                        ButtonSegment(
                          value: ThemeMode.light,
                          icon: Icon(Icons.light_mode_outlined),
                          label: Text('Light'),
                        ),
                        ButtonSegment(
                          value: ThemeMode.dark,
                          icon: Icon(Icons.dark_mode_outlined),
                          label: Text('Dark'),
                        ),
                      ],
                      selected: {settings.mode},
                      onSelectionChanged: (value) => ref
                          .read(themeSettingsProvider.notifier)
                          .setThemeMode(value.first),
                    ),
                  ),
                  const SizedBox(height: 16),
                  _SettingsCard(
                    title: 'Theme style',
                    subtitle: 'Select a ready-made rider color system.',
                    icon: Icons.palette_outlined,
                    child: Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: [
                        for (final style in AppThemeStyle.values)
                          ChoiceChip(
                            avatar: Icon(
                              _styleIcon(style),
                              size: 17,
                              color: settings.style == style
                                  ? palette.textOnPrimary
                                  : palette.primary,
                            ),
                            label: Text(_styleLabel(style)),
                            selected: settings.style == style,
                            onSelected: (_) => ref
                                .read(themeSettingsProvider.notifier)
                                .setThemeStyle(style),
                          ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 22),
                  _ColorSection(
                    title: 'Light palette',
                    subtitle: 'Colors used on bright surfaces.',
                    icon: Icons.light_mode_rounded,
                    primary: _lightPrimary,
                    secondary: _lightSecondary,
                    accent: _lightAccent,
                    onApply: () => _applyCustom(Brightness.light),
                  ),
                  const SizedBox(height: 16),
                  _ColorSection(
                    title: 'Dark palette',
                    subtitle: 'Higher-contrast colors for dark surfaces.',
                    icon: Icons.dark_mode_rounded,
                    primary: _darkPrimary,
                    secondary: _darkSecondary,
                    accent: _darkAccent,
                    onApply: () => _applyCustom(Brightness.dark),
                  ),
                  const SizedBox(height: 20),
                  OutlinedButton.icon(
                    onPressed: () async {
                      await ref.read(themeSettingsProvider.notifier).reset();
                      if (mounted) {
                        _setControllers(ref.read(themeSettingsProvider));
                        setState(() {});
                      }
                    },
                    icon: const Icon(Icons.restart_alt_rounded),
                    label: const Text('Restore default appearance'),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }

  Future<void> _applyCustom(Brightness brightness) async {
    final controllers = brightness == Brightness.light
        ? [_lightPrimary, _lightSecondary, _lightAccent]
        : [_darkPrimary, _darkSecondary, _darkAccent];
    final colors = controllers.map((item) => _parseHex(item.text)).toList();
    if (colors.any((color) => color == null)) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Use valid six-digit hex colors.')),
      );
      return;
    }
    await ref.read(themeSettingsProvider.notifier).setCustomSeeds(
          brightness: brightness,
          seeds: ThemeSeeds(
            primary: colors[0]!,
            secondary: colors[1]!,
            accent: colors[2]!,
          ),
        );
  }

  void _setControllers(ThemeSettings settings) {
    _lightPrimary.text = _hex(settings.lightSeeds.primary);
    _lightSecondary.text = _hex(settings.lightSeeds.secondary);
    _lightAccent.text = _hex(settings.lightSeeds.accent);
    _darkPrimary.text = _hex(settings.darkSeeds.primary);
    _darkSecondary.text = _hex(settings.darkSeeds.secondary);
    _darkAccent.text = _hex(settings.darkSeeds.accent);
  }
}

class _ColorSection extends StatelessWidget {
  const _ColorSection({
    required this.title,
    required this.subtitle,
    required this.icon,
    required this.primary,
    required this.secondary,
    required this.accent,
    required this.onApply,
  });

  final String title;
  final String subtitle;
  final IconData icon;
  final TextEditingController primary;
  final TextEditingController secondary;
  final TextEditingController accent;
  final VoidCallback onApply;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(22),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                width: 42,
                height: 42,
                decoration: BoxDecoration(
                  color: palette.primarySoft,
                  borderRadius: BorderRadius.circular(13),
                ),
                child: Icon(icon, color: palette.primary),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      title,
                      style: Theme.of(context).textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.w800,
                          ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      subtitle,
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(
                            color: palette.textMuted,
                          ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 18),
          _HexField(label: 'Primary', controller: primary),
          const SizedBox(height: 12),
          _HexField(label: 'Secondary', controller: secondary),
          const SizedBox(height: 12),
          _HexField(label: 'Accent', controller: accent),
          const SizedBox(height: 16),
          SizedBox(
            width: double.infinity,
            child: FilledButton.icon(
              onPressed: onApply,
              icon: const Icon(Icons.check_rounded),
              label: const Text('Apply palette'),
            ),
          ),
        ],
      ),
    );
  }
}

class _SettingsCard extends StatelessWidget {
  const _SettingsCard({
    required this.title,
    required this.subtitle,
    required this.icon,
    required this.child,
  });

  final String title;
  final String subtitle;
  final IconData icon;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(22),
        border: Border.all(color: palette.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(icon, color: palette.primary),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  title,
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 4),
          Text(
            subtitle,
            style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: palette.textMuted,
                ),
          ),
          const SizedBox(height: 16),
          SizedBox(width: double.infinity, child: child),
        ],
      ),
    );
  }
}

class _AppearanceIntro extends StatelessWidget {
  const _AppearanceIntro({required this.settings});

  final ThemeSettings settings;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Container(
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
        children: [
          Container(
            width: 58,
            height: 58,
            decoration: BoxDecoration(
              color: palette.textOnPrimary.withValues(alpha: 0.14),
              borderRadius: BorderRadius.circular(18),
            ),
            child: Icon(
              Icons.auto_awesome_rounded,
              color: palette.accent,
              size: 30,
            ),
          ),
          const SizedBox(width: 14),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  _styleLabel(settings.style),
                  style: TextStyle(
                    color: palette.textOnPrimary,
                    fontSize: 17,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 4),
                Text(
                  'Your active theme is applied across every rider screen.',
                  style: TextStyle(
                    color: palette.textOnPrimary.withValues(alpha: 0.76),
                    fontSize: 12,
                    height: 1.35,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _HexField extends StatelessWidget {
  const _HexField({required this.label, required this.controller});

  final String label;
  final TextEditingController controller;

  @override
  Widget build(BuildContext context) {
    return TextField(
      controller: controller,
      maxLength: 7,
      textCapitalization: TextCapitalization.characters,
      decoration: InputDecoration(
        labelText: label,
        hintText: '#176FA8',
        counterText: '',
        prefixIcon: ValueListenableBuilder<TextEditingValue>(
          valueListenable: controller,
          builder: (_, value, __) {
            final color = _parseHex(value.text) ?? context.palette.border;
            return Padding(
              padding: const EdgeInsets.all(12),
              child: DecoratedBox(
                decoration: BoxDecoration(
                  color: color,
                  shape: BoxShape.circle,
                  border: Border.all(color: context.palette.border),
                ),
              ),
            );
          },
        ),
      ),
    );
  }
}

String _styleLabel(AppThemeStyle style) {
  return switch (style) {
    AppThemeStyle.railConnect => 'Classic',
    AppThemeStyle.nextGen => 'NextGen Web',
    AppThemeStyle.tourism => 'Tourism',
    AppThemeStyle.custom => 'Custom',
  };
}

IconData _styleIcon(AppThemeStyle style) {
  return switch (style) {
    AppThemeStyle.railConnect => Icons.train_rounded,
    AppThemeStyle.nextGen => Icons.auto_awesome_rounded,
    AppThemeStyle.tourism => Icons.landscape_rounded,
    AppThemeStyle.custom => Icons.tune_rounded,
  };
}

Color? _parseHex(String input) {
  final value = input.trim().replaceFirst('#', '');
  if (!RegExp(r'^[0-9A-Fa-f]{6}$').hasMatch(value)) return null;
  return Color(int.parse('FF$value', radix: 16));
}

String _hex(Color color) {
  final value = color.toARGB32().toRadixString(16).padLeft(8, '0');
  return '#${value.substring(2).toUpperCase()}';
}
