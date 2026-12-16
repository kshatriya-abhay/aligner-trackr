# Contributing

Thanks for your interest. Aligner Trackr is a small app maintained in spare time, so please keep changes focused.

- **Bugs and ideas:** open an [issue](https://github.com/kshatriya-abhay/aligner-trackr/issues). For a bug, include your phone, Android version, the app version (shown under About) and the steps to reproduce it.
- **Pull requests:** for anything beyond a small fix, open an issue first so we can agree on the approach. Run `mise run check` (unit tests and lint) before sending it; CI runs the same checks.
- **Libraries:** the app has few dependencies on purpose. A new one must be Apache 2.0 or MIT, and needs adding to `Licenses` in `ui/AboutScreen.kt` and to the README's Credits.
- **Privacy:** the app has no internet permission, and changes that add network access, analytics or tracking won't be accepted.

How to build and test: [README](README.md#building) and [docs/development.md](docs/development.md).

By contributing, you agree that your contribution is licensed under the [MIT License](LICENSE).
