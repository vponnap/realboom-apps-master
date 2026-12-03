import 'package:cached_network_image/cached_network_image.dart';
import 'package:cached_network_image_platform_interface/cached_network_image_platform_interface.dart'
    show ImageRenderMethodForWeb;
import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/network/auth_headers_provider.dart';
import '../../../../core/theme/app_theme.dart';
import '../../data/photo_repository.dart';

/// Every photo request needs the same Bearer header as any other API call —
/// `cached_network_image` needs it supplied synchronously, hence the
/// `authHeadersProvider` FutureProvider wrapping. The server decides
/// blur-vs-full-res per viewer per request, so this never tries to guess
/// that client-side.
class ProfilePhoto extends ConsumerWidget {
  const ProfilePhoto({
    super.key,
    required this.profileId,
    this.photoId,
    this.size = 64,
    this.width,
    this.height,
    this.borderRadius,
  });

  final String profileId;
  final String? photoId;

  /// Convenience for the square case; [width]/[height] override it when a
  /// caller needs a non-square frame (the full-bleed profile header).
  final double size;

  final double? width;
  final double? height;
  final BorderRadius? borderRadius;

  double get _width => width ?? size;
  double get _height => height ?? size;

  /// Only reached when the frame is unbounded in both axes, which no current
  /// caller does - a visible icon beats an invisible zero-sized one if one ever does.
  static const double _fallbackExtent = 64;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final radius = borderRadius ?? BorderRadius.circular(16);
    final palette = context.palette;

    Widget placeholder() => Container(
      width: _width,
      height: _height,
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [palette.pasupuSoft, palette.kumkumSoft],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
      ),
      alignment: Alignment.center,
      // Callers that fill their parent pass `size: double.infinity` (the search
      // and match result cards do), and infinity * 0.5 is still infinity - which
      // trips a non-finite fontSize assertion inside Icon and takes the whole
      // card subtree down with it. The real extent is only known at layout time
      // in that case, so measure rather than compute it from the declared size.
      child: LayoutBuilder(
        builder: (context, constraints) {
          final declared = _width < _height ? _width : _height;
          final measured = constraints.maxWidth < constraints.maxHeight
              ? constraints.maxWidth
              : constraints.maxHeight;
          final extent = declared.isFinite
              ? declared
              : (measured.isFinite ? measured : _fallbackExtent);
          return Icon(
            PhosphorIconsBold.user,
            color: palette.kumkum.withValues(alpha: 0.55),
            size: extent * 0.5,
          );
        },
      ),
    );

    if (photoId == null) {
      return ClipRRect(borderRadius: radius, child: placeholder());
    }

    final headersAsync = ref.watch(authHeadersProvider);
    final url = ref.read(photoRepositoryProvider).photoUrl(profileId, photoId!);

    return ClipRRect(
      borderRadius: radius,
      child: headersAsync.when(
        data: (headers) => CachedNetworkImage(
          imageUrl: url,
          httpHeaders: headers,
          // Web defaults to a plain <img> tag (ImageRenderMethodForWeb.HtmlImage),
          // which silently can't send httpHeaders at all — every authenticated
          // photo request would 401. HttpGet routes through a real fetch/XHR
          // that actually attaches the Authorization header.
          imageRenderMethodForWeb: ImageRenderMethodForWeb.HttpGet,
          width: _width,
          height: _height,
          fit: BoxFit.cover,
          placeholder: (_, _) => placeholder(),
          errorWidget: (_, _, _) => placeholder(),
        ),
        loading: placeholder,
        error: (_, _) => placeholder(),
      ),
    );
  }
}
