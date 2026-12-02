# 13.57.0

Release date: 02-12-2026

---

## New Features

### External plugin screens can open a page in a new tab

A screen of an external plugin can now open a page outside Valtimo in a new browser tab, for example a form on a forms server, while the Valtimo page stays open. Which pages are allowed is decided by you: the plugin marks one of its configuration settings as the address of such pages, and the pages under the address you enter there are the only ones it can open. The **Permissions & plugins** step lists them under **Pages opened in a new tab**. A page only opens after the user clicks in the plugin screen, and the new tab has no access to Valtimo.

Plugins that open pages this way are built with plugin SDK 1.2.0; a plugin that does not use it is not affected.

More information: [Reviewing permissions](../../../configuration-guides/plugins/external-plugins/configure-a-plugin.md#reviewing-permissions).

---

## Enhancements

### New enhancement title

New enhancement explanation.

---

## Bugfixes

| Area | Fix |
|------|-----|
| Area name | New bugfix. |
