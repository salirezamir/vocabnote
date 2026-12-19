# Third-Party Licenses & Notices

While the **Vocab Notebook** application source code is licensed under the [MIT License](LICENSE), this repository and its built Android APK include or depend on third-party fonts and open-source libraries governed by their own respective licenses.

---

## 1. Bundled Fonts (SIL Open Font License 1.1)

The following font files stored in `app/src/main/res/font/` are licensed under the **SIL Open Font License, Version 1.1 (OFL-1.1)** and are **not** covered by the MIT License:

- **Newsreader** (`newsreader.ttf`) — Copyright © The Newsreader Project Authors (Production Type). Licensed under SIL OFL 1.1.
- **Plus Jakarta Sans** (`plus_jakarta_sans.ttf`) — Copyright © The Plus Jakarta Sans Project Authors (Tokotype). Licensed under SIL OFL 1.1.
- **JetBrains Mono** (`jetbrains_mono.ttf`) — Copyright © 2020 JetBrains s.r.o. Licensed under SIL OFL 1.1.

### SIL Open Font License 1.1 Summary

Permission is hereby granted, free of charge, to any person obtaining a copy of the Font Software, to use, study, copy, merge, embed, modify, redistribute, and sell modified and unmodified copies of the Font Software, subject to the following conditions:

1. Neither the Font Software nor any of its individual components, in Original or Modified Versions, may be sold by itself.
2. Original or Modified Versions of the Font Software may be bundled, redistributed and/or sold with any software, provided that each copy contains the above copyright notice and this license.
3. No Modified Version of the Font Software may use the Reserved Font Name(s) unless explicit written permission is granted by the corresponding Copyright Holder.
4. The name(s) of the Copyright Holder(s) or the Author(s) of the Font Software shall not be used to promote, endorse or advertise any Modified Version, except to acknowledge the contribution(s) of the Copyright Holder(s) and the Author(s) or with their explicit written permission.
5. The Font Software, modified or unmodified, in part or in whole, must be distributed entirely under this license, and must not be distributed under any other license.

Full text: <https://openfontlicense.org/open-font-license-official-text/>

---

## 2. Open-Source Libraries

### Public Domain
- **XZ for Java (`org.tukaani:xz`)** — Placed in the public domain by the Tukaani Project authors.

### Apache License 2.0
The following dependencies are licensed under the **Apache License, Version 2.0** (<https://www.apache.org/licenses/LICENSE-2.0>):
- **Kotlin Standard Library & Kotlinx Coroutines** (JetBrains s.r.o.)
- **AndroidX / Jetpack Libraries** (Core KTX, Activity Compose, Lifecycle, Room, DataStore, Credentials, Jetpack Compose, Material 3, Material Icons) (The Android Open Source Project / Google LLC)
- **Firebase Android SDK** (Auth, Firestore, AI Logic, App Check) (Google LLC)
- **OkHttp, Retrofit & Moshi** (Square, Inc.)

### Eclipse Public License 1.0 (Test-Only)
- **JUnit 4** (`junit:junit`) — Used strictly for local unit testing; not bundled in release APKs.

---

## 3. Third-Party Dictionary Data Notice

This repository does **not** include, bundle, or redistribute any Longman (LDOCE) or third-party proprietary dictionary database files or audio/image media assets. Any local SQLite database imported at runtime is supplied independently by the user.
