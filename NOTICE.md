# B+ Advanced Survey

Copyright (C) 2026 Bplus Software (Basem Helmy)

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version. It is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY. See the file LICENSE for the full text.

## Third-party components shipped in the app

| Component | Version | License |
| --- | --- | --- |
| osmdroid-android | 6.1.18 | Apache-2.0 |
| androidx.core and its AndroidX dependencies (annotation, collection, concurrent-futures, interpolator, lifecycle, arch core, versionedparcelable) | 1.12.0 | Apache-2.0 |
| Kotlin standard library (pulled in by AndroidX) | 1.8.22 | Apache-2.0 |
| JetBrains annotations | 13.0 | Apache-2.0 |
| GNU LibreDWG (native library, arm64 only: reads and writes DWG; built unmodified, linked into libdwgjni.so) | 0.15 | GPL-3.0-or-later |
| Guava listenablefuture (empty marker artifact, no classes; its POM has no license field, mvnrepository lists it as Apache-2.0, not verified in the POM itself) | 1.0 | Apache-2.0 |

Apache-2.0 code can be combined into a GPLv3 program. Licenses are read from each component's POM file.

## Used only to build and test (not shipped)

JUnit 4.13.2 (EPL-1.0), org.json 20231013 (JSON License), Robolectric 4.11.1 (MIT).

## Map data

Map tiles are data, not code. Show "(c) OpenStreetMap contributors" and the Esri imagery credit in the app, and follow the tile providers' terms.

## DWG library (LibreDWG) source and build

The app includes GNU LibreDWG 0.15 (GPLv3 or later), unmodified, inside lib/arm64-v8a/libdwgjni.so.
- Source: https://ftp.gnu.org/gnu/libredwg/libredwg-0.15.tar.gz (SHA-256 5e6ffef2d680079e25029a88058ca8a1ccae735924ce0bc576331107da740fe6). Also offered with the release.
- Our wrapper code (reader, writer, JNI): native/dwg/dwgtext.c, dwgwrite.c, dwgjni.c in this repository.
- Exact build steps and configure flags: native/dwg/BUILD.txt (Android NDK r26b, API 24, arm64-v8a).
- Writing DWG is limited to the R2000 format and is experimental; it has not been confirmed in AutoCAD.
