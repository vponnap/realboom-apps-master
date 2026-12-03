/// A FORM_POST checkout (PayU) is an auto-submitted HTML form, not a link, so
/// `url_launcher` can't open it — the fields have to be POSTed. On web that's
/// a real form element built by the shim in `web/index.html`; on Android/iOS
/// it needs an in-app WebView, which this app doesn't depend on yet — see
/// [submitCheckoutFormWeb] in `form_post_launcher_stub.dart`.
library;

export 'form_post_launcher_stub.dart'
    if (dart.library.js_interop) 'form_post_launcher_web.dart';
