# Architecture decisions

One file per decision, for both apps. A change is a new ADR; the old one is marked "replaced by ADR-NNNN".

ADR-0001 to ADR-0008 were written for the Android repository before both apps moved into this one (ADR-0009): their paths are relative to `android/`, and `docs/` means this folder.

| ADR | Title | Status |
|---|---|---|
| [0001](0001-native-kotlin-compose.md) | Native Android app in Kotlin with Jetpack Compose | accepted |
| [0002](0002-renderer-core-plain-kotlin.md) | Renderer as a plain Kotlin module shared by app and JVM tool | accepted |
| [0003](0003-settings-json-compatible.md) | Settings JSON compatible with the macOS app | accepted |
| [0004](0004-parity-against-macos.md) | Parity tests against macOS reference images | accepted |
| [0005](0005-android-app-shell.md) | Android app shell: one screen, ViewModel, gallery export | accepted |
| [0006](0006-design-v1.md) | Design v1: warm neutrals around the mandala, one amber accent | accepted |
| [0007](0007-free-and-pro.md) | Free app with a one-time Pro unlock; public-domain quotes only | accepted, free part replaced by ADR-0016 |
| [0008](0008-open-source-gpl.md) | Both apps open source under GPL-3.0, sold as store builds | accepted; replaced by 0023 once the repository is private |
| [0009](0009-one-public-repository.md) | One public repository for both apps | accepted; replaced by 0023 once the repository is private |
| [0010](0010-export-formats-and-framing.md) | Export formats and framing: portrait images with the mandala placed by hand | accepted |
| [0011](0011-layer-positions.md) | Layer positions: each layer and the emblem placed on their own | accepted |
| [0012](0012-app-name-dahlia.md) | App name: Dahlia – Mandala Maker | accepted |
| [0013](0013-svg-line-drawing.md) | SVG line drawing as a Pro export | accepted |
| [0014](0014-pro-wallpapers-and-finish.md) | Pro wallpapers and a finishing step | accepted |
| [0015](0015-iphone-app.md) | iPhone app on the shared Kotlin core | accepted |
| [0016](0016-one-pro-line.md) | One line between free and Pro for Android and iPhone | accepted, point 4 amended for iPhone widgets |
| [0017](0017-text-after-scene-effects.md) | Text above the finished scene | accepted |
| [0018](0018-effects-reach-emblem-and-text.md) | Which layers the scene effects reach | accepted |
| [0019](0019-languages-and-quotes.md) | App languages and quotes per language | accepted |
| [0020](0020-home-screen-widget.md) | Home screen widget "Mandala of the day" | accepted |
| [0021](0021-own-palettes.md) | Own palettes on Android | accepted |
| [0022](0022-shared-billing-library.md) | Pro purchase through the shared tearoom-android-kit | accepted |
| [0023](0023-private-repository.md) | The repository becomes private; the apps stay available as ready builds | accepted |
