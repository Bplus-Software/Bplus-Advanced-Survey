# B+ Survey Navigator

Android app: survey points on a map, guidance to a point, CAD-style drawing and measuring, DXF import and export, projects with their own coordinate systems.

License: GNU GPL v3 or later (see LICENSE and NOTICE.md).

## Build

Needs JDK 17, the Android SDK (platform 34) and Gradle 8.4.

    gradle :app:testDebugUnitTest :app:assembleRelease

The release APK is unsigned. Sign it with your own key (apksigner). No keys, keystores or passwords belong in this repository. Do not commit real survey files.

## DWG library

DWG support uses GNU LibreDWG 0.15 (GPLv3 or later), unmodified. Source and build steps: see NOTICE.md and native/dwg/BUILD.txt.
