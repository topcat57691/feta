# FETA Android companion (experimental)
Native Kotlin, Android RemoteViews home-screen widget; no changes to the web application or Worker. Target 4 columns by 1 row; exact dimensions are launcher-dependent. Android 8+.

Install the APK from GitHub Actions → Android widget APK → feta-android-debug (unzip, open APK and allow installation from your chosen source). Open FETA and use Add home screen widget, or long-press the launcher and select Widgets → FETA.

Demo is the default and never calls the live API. Tap Health, Energy, ready job or Quick action. To test actual household updates, choose Load household profiles, select yourself, enter your FETA PIN and connect. The PIN is verified once and not persisted. The existing single-household API does not enforce person authentication on every write; this app does not improve that underlying security limitation. No database credentials are included.

Live health uses the existing binary feelingOkay daily check (false means unchecked, not a medical diagnosis), and energy uses existing 1–5 capacity. Demo has four illustrative health settings. Ready jobs use explicit laundry instance actions and dishwasher clean state, oldest first. Start wash uses an existing waiting load or creates one; a failed start can leave a waiting load, so check the web UI before retrying. Run dishes only advances from filling. No automatic write retries. The existing daily toggle and dishwasher advance APIs are not atomic compare-and-set; concurrent changes remain a limitation.

Refresh every 30 minutes subject to Android scheduling, or via Quick action → Refresh; jobs are refreshed before displaying actions and before applying them. Writes refresh the snapshot. Stale or failed mutations show a retry message; inspect the live web state if the response was lost. No push or notifications yet. The APK is debug-signed by the runner; subsequent builds may require uninstall/reinstall until persistent private signing is configured.

Build locally with JDK 17, Android SDK 35 and Gradle 8.9: gradle -p android :app:testDebugUnitTest :app:lintDebug :app:assembleDebug. No production deploy is needed for the companion.
