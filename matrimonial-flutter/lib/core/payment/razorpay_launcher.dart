/// Razorpay's checkout widget has no single cross-platform entry point: on
/// Android/iOS it's the `razorpay_flutter` plugin's native sheet, on web it's
/// the `checkout.js` script loaded by `web/index.html`. This conditional
/// export keeps that split out of the calling code — see [openRazorpayWeb].
library;

export 'razorpay_launcher_stub.dart'
    if (dart.library.js_interop) 'razorpay_launcher_web.dart';
