# B+ Survey Navigator

Copyright (C) 2026 Bplus Software (Basem Helmy)

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version. It is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY. See the file LICENSE for the full text.

## Third-party components shipped in the app

| Component | Version | License |
| --- | --- | --- |
| osmdroid-android | 6.1.18 | Apache-2.0 |
| androidx.core and its AndroidX dependencies (annotation, collection, concurrent-futures, interpolator, lifecycle, arch core, versionedparcelable) | 1.12.0 | Apache-2.0 |
| Kotlin standard library (pulled in by AndroidX) | 1.8.22 | Apache-2.0 |
| JetBrains annotations | 13.0 | Apache-2.0 |
| Guava listenablefuture (empty marker artifact, no classes; its POM has no license field, mvnrepository lists it as Apache-2.0, not verified in the POM itself) | 1.0 | Apache-2.0 |

Apache-2.0 code can be combined into a GPLv3 program. Licenses are read from each component's POM file.

## Used only to build and test (not shipped)

JUnit 4.13.2 (EPL-1.0), org.json 20231013 (JSON License), Robolectric 4.11.1 (MIT).

## Map data

Map tiles are data, not code. Show "(c) OpenStreetMap contributors" and the Esri imagery credit in the app, and follow the tile providers' terms.

## Not included

No DWG library is included in this version. DWG support through LibreDWG (GPLv3 or later) is planned for a later version; its notice will be added here before that code ships.
