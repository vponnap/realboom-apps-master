import 'package:flutter/material.dart';

class AppScrollView extends StatefulWidget {
  const AppScrollView({
    super.key,
    required this.children,
    required this.padding,
    this.separator,
  });

  final List<Widget> children;
  final EdgeInsetsGeometry padding;
  final Widget? separator;

  @override
  State<AppScrollView> createState() => _AppScrollViewState();
}

class AppSingleScrollView extends StatefulWidget {
  const AppSingleScrollView({
    super.key,
    required this.child,
    required this.padding,
  });

  final Widget child;
  final EdgeInsetsGeometry padding;

  @override
  State<AppSingleScrollView> createState() => _AppSingleScrollViewState();
}

class _AppSingleScrollViewState extends State<AppSingleScrollView> {
  late final ScrollController _controller;

  @override
  void initState() {
    super.initState();
    _controller = ScrollController();
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scrollbar(
      controller: _controller,
      interactive: true,
      child: SingleChildScrollView(
        controller: _controller,
        keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
        physics: const BouncingScrollPhysics(
          parent: AlwaysScrollableScrollPhysics(),
        ),
        padding: widget.padding,
        child: widget.child,
      ),
    );
  }
}

class _AppScrollViewState extends State<AppScrollView> {
  late final ScrollController _controller;

  @override
  void initState() {
    super.initState();
    _controller = ScrollController();
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final children = widget.separator == null
        ? widget.children
        : <Widget>[
            for (var i = 0; i < widget.children.length; i++) ...[
              widget.children[i],
              if (i < widget.children.length - 1) widget.separator!,
            ],
          ];

    return Scrollbar(
      controller: _controller,
      interactive: true,
      child: ListView(
        controller: _controller,
        keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
        physics: const BouncingScrollPhysics(
          parent: AlwaysScrollableScrollPhysics(),
        ),
        padding: widget.padding,
        children: children,
      ),
    );
  }
}
