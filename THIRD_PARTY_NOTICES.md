# Third-Party Notices

Nexus ADB is independently implemented. The following third-party materials are used through declared Gradle dependencies. Their licenses remain governed by the original authors and license texts.

| Component | Usage in Nexus ADB | License path selected or declared | Source |
| --- | --- | --- | --- |
| `libadb-android` 3.1.1 | Android-side ADB pairing, connection and stream protocol implementation | Apache License 2.0 selected from the upstream dual license | [MuntashirAkon/libadb-android](https://github.com/MuntashirAkon/libadb-android) |
| Bouncy Castle `bcprov` / `bcpkix` 1.81 | Generation of the local X.509 certificate that identifies this ADB client | MIT-style Bouncy Castle License | [Bouncy Castle](https://www.bouncycastle.org/licence.html) |
| AndroidX DataStore | Non-sensitive local device directory | Apache License 2.0 | [AndroidX](https://developer.android.com/jetpack/androidx) |
| AndroidX Security Crypto | Encrypted local protection for ADB client identity material | Apache License 2.0 | [AndroidX](https://developer.android.com/jetpack/androidx) |
| Jetpack Compose / Material 3 | Native Android user interface | Apache License 2.0 | [AndroidX](https://developer.android.com/jetpack/androidx) |

The project does **not** copy or bundle code, artwork, APIs, Binder interfaces, binaries, marks or branding from Shizuku or Stellar. They are design references only:

| Reference project | Relationship |
| --- | --- |
| [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku) | Referenced for architecture principles around explicit privilege activation, service/session separation and authorization visibility. |
| [roro2239/Stellar](https://github.com/roro2239/Stellar) | Referenced for its permission/session management concepts; no Stellar code or resources are included. |

Before any store release, maintainers should generate and review a dependency report for the exact build, ship all required license texts and notices, and confirm the compatibility of every transitive dependency with their chosen distribution channel.
