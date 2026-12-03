# i18n fragments

Drop `<name>.<lang>.json` files here (all 7 languages: en hi ta te kn ml ar), each an object whose only top-level key
is `reports` (e.g. `{ "reports": { "systemConfig": { ... } } }`), then run `node scripts/merge-i18n-fragments.mjs`
from `realboom-reports-web/`. Rules and options: the header of `scripts/merge-i18n-fragments.mjs`.
This folder is empty between merges; merged fragments are deleted by the script.
