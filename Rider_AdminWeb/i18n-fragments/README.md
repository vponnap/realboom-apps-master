# i18n fragments

Drop `<name>.<lang>.json` files here (all 7 languages: en hi ta te kn ml ar), each an object whose top-level keys
are `admin*` namespaces, then run `node scripts/merge-i18n-fragments.mjs` from `Rider_AdminWeb/`.
Full rules and options: the header of `scripts/merge-i18n-fragments.mjs` and `docs/ADMIN_FOUNDATION.md`.
This folder is empty between merges; merged fragments are deleted by the script.
