import 'package:flutter/material.dart';

import '../theme/app_theme.dart';

class CommonCarouselItem {
  const CommonCarouselItem({
    required this.image,
    required this.title,
    this.subtitle,
  });

  final String image;
  final String title;
  final String? subtitle;
}

class CommonCarousel extends StatelessWidget {
  const CommonCarousel({
    super.key,
    required this.controller,
    required this.items,
    required this.selectedIndex,
    required this.onPageChanged,
    this.height = 190,
    this.onTap,
  });

  final PageController controller;
  final List<CommonCarouselItem> items;
  final int selectedIndex;
  final ValueChanged<int> onPageChanged;
  final double height;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        SizedBox(
          height: height,
          child: PageView.builder(
            controller: controller,
            itemCount: items.length,
            onPageChanged: onPageChanged,
            itemBuilder: (context, index) {
              final item = items[index];
              return Padding(
                padding: const EdgeInsets.symmetric(horizontal: 4),
                child: InkWell(
                  onTap: onTap,
                  borderRadius: AppRadius.cardLarge,
                  child: ClipRRect(
                    borderRadius: AppRadius.cardLarge,
                    child: Stack(
                      fit: StackFit.expand,
                      children: [
                        Image.asset(item.image, fit: BoxFit.cover),
                        const DecoratedBox(
                          decoration: BoxDecoration(
                            gradient: LinearGradient(
                              colors: [Color(0xAAFFFFFF), Color(0x11000000), Color(0x66000000)],
                              stops: [0, 0.48, 1],
                              begin: Alignment.topCenter,
                              end: Alignment.bottomCenter,
                            ),
                          ),
                        ),
                        Positioned(
                          left: 18,
                          right: 18,
                          bottom: 18,
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                item.title,
                                maxLines: 2,
                                overflow: TextOverflow.ellipsis,
                                style: Theme.of(context).textTheme.titleLarge?.copyWith(
                                      color: Colors.white,
                                      fontWeight: FontWeight.w900,
                                    ),
                              ),
                              if (item.subtitle != null) ...[
                                const SizedBox(height: 4),
                                Text(
                                  item.subtitle!,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                                        color: Colors.white.withValues(alpha: 0.82),
                                        fontWeight: FontWeight.w600,
                                      ),
                                ),
                              ],
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              );
            },
          ),
        ),
        const SizedBox(height: 12),
        CommonCarouselDots(count: items.length, selected: selectedIndex),
      ],
    );
  }
}

class CommonCarouselDots extends StatelessWidget {
  const CommonCarouselDots({super.key, required this.count, required this.selected});

  final int count;
  final int selected;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      mainAxisAlignment: MainAxisAlignment.center,
      children: List.generate(count, (index) {
        final active = index == selected;
        return AnimatedContainer(
          duration: const Duration(milliseconds: 220),
          width: active ? 24 : 7,
          height: 7,
          margin: const EdgeInsets.symmetric(horizontal: 3),
          decoration: BoxDecoration(
            color: active ? palette.accentBlue : palette.border,
            borderRadius: BorderRadius.circular(AppRadius.sm),
          ),
        );
      }),
    );
  }
}


