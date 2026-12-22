# Build and verify PressShelf

For installation and first use, start with the [user guide](../README.md). The tools below are for developers. Neither client requires a separately installed JDK, .NET SDK or office suite.

## Prerequisites

- Use a 64-bit JDK 21 with `JAVA_HOME` set. The checked-in wrapper pins Gradle 9.9.3 and its distribution checksum. No global Gradle installation is needed.
- Install Android SDK Platform 37.2, Platform Tools and Build Tools 37.0.0 from Android Studio or the command-line tools. Set `ANDROID_HOME` to the SDK directory or use `sdk.dir` in a local `local.properties`.
- Use Windows x64 with the .NET 8 SDK to create the MSI and compile the isolated .NET Framework 4.8 WebView2 helper. Compose uses the Windows JDK's `jpackage` and downloads the WiX tools as part of packaging. A desktop session is needed for interactive use.
- The first Gradle run downloads plugins and dependencies from the configured repositories. Offline tests use local fixtures. The optional feed check makes HTTPS requests.

Clone the repository and run commands from its root. On Windows use `.\gradlew.bat` wherever these examples show `./gradlew`.

## Run and package

| Goal | Command | Output |
| --- | --- | --- |
| Run the desktop app | `./gradlew :desktopApp:run` | Opens a desktop window |
| Bundle a desktop runtime | `./gradlew :desktopApp:createDistributable` | `desktopApp/build/compose/binaries/main/app/` |
| Build the Windows x64 installer | `.\gradlew.bat :desktopApp:packageMsi` | `desktopApp\build\compose\binaries\main\msi\PressShelf-2.1.0.msi` |
| Build the Android pilot | `./gradlew :androidApp:assemblePilot` | `androidApp/build/outputs/apk/pilot/androidApp-pilot.apk` |
| Install the pilot on a connected test device | `./gradlew :androidApp:installPilot` | `org.wd_fz.pressshelf.pilot` |
| Install a debug build | `./gradlew :androidApp:installDebug` | `org.wd_fz.pressshelf.debug` |
| Build an unsigned production variant | `./gradlew :androidApp:assembleRelease` | `androidApp/build/outputs/apk/release/` |

The [build workflow](../.github/workflows/packages.yml) packages both targets on push or manual dispatch. It runs the desktop tests, checks synthetic DOCX files, installs the MSI and checks for a responsive application window with system Java removed from the process search path. The Android job checks the signing certificate and native library alignment, launches the pilot and runs device tests in an emulator.

The **pilot** is a non-debuggable build signed with the build machine's Android debug key. A fresh hosted runner may have a different signing key. The separate pilot package keeps test data apart from debug and production installations. [Android signing instructions](https://developer.android.com/studio/publish/app-signing) · [Windows SignTool](https://learn.microsoft.com/windows/win32/seccrypto/signtool)

The production application ID is `org.wd_fz.pressshelf`. The launcher is `org.wd_fz.pressshelf.MainActivity`. Android treats the former `org.pressshelf` application ID as a separate installation, even with the same signing certificate.

## Prepare a stable release

1. Set `pressShelfVersion` in `gradle.properties` for both installers. Increase `pressShelfVersionCode` and add `docs/releases/v<version>.md`. Update the download instructions.
2. Restrict the GitHub environment `android-release` to the `main` branch. Store the signing identity in its secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`. Keep the original key backed up securely for future updates.
3. Run **Build PressShelf** on `main` with **Sign the Android release and stage a GitHub draft from main** selected, or use a merge commit title starting with `Prepare release v`. Only one run is needed. The runner signs the unsigned production APK separately from Gradle, verifies the signature and alignment, then installs and opens the exact signed file on Android 16.
4. After the Windows, Android and cross-platform document checks pass, review the draft, its target commit, checksums and signing certificate before publishing. The Windows MSI is unsigned.

## Reproduce the checks

```sh
./gradlew :shared:jvmTest :desktopApp:test :androidApp:lintDebug
adb devices
./gradlew :shared:connectedAndroidDeviceTest :androidApp:connectedDebugAndroidTest --continue
```

Use a dedicated test device or emulator for connected tests. Gradle installs instrumentation packages and can remove the debug application at the end. A test never needs the pilot library. The desktop test harness drives both the phone and split layouts.

| Report | Path |
| --- | --- |
| JVM tests | `shared/build/reports/tests/jvmTest/index.html` |
| Desktop workflow tests | `desktopApp/build/reports/tests/test/index.html` |
| Device tests | `shared/build/reports/androidTests/` and `androidApp/build/reports/androidTests/` |
| Android lint | `androidApp/build/reports/lint-results-debug.html` |
| Synthetic articles | `shared/build/reports/articles/sourced.docx` and `offline.docx` |

The installed Windows launcher also accepts `--verify-installation`. This runs the same in-memory FTS5, revision and DOCX check as the Android package test. It keeps the user's library untouched. Test the exit code in PowerShell.

```powershell
$app = Join-Path $env:LOCALAPPDATA 'PressShelf\PressShelf.exe'
$check = Start-Process -FilePath $app -ArgumentList '--verify-installation' -Wait -PassThru
$check.ExitCode
```

To write the two synthetic files, pass a new directory as the second argument. For example, from a writable folder use `Start-Process -FilePath $app -ArgumentList '--verify-installation samples' -Wait`. The launcher creates `samples` and refuses to overwrite an existing directory. Android's test runner copies its two files into the device-specific subfolder under `androidApp/build/outputs/connected_android_test_additional_output/`.

For an independent schema and hyperlink check, install the .NET 8 SDK on a development machine. After the JVM tests, run the following command. Every file should report zero validation issues.

```sh
dotnet run --project checks/docx -- shared/build/reports/articles/sourced.docx shared/build/reports/articles/offline.docx
```

Extra DOCX paths can be supplied as arguments. To compare both pairs, run `dotnet run --project checks/docx -- --compare windows-folder android-folder` with the two output directories. This checks the six uncompressed OOXML parts in each pair before running the schema and hyperlink checks. See the [pilot guide](PILOT.md) for the separate Word and WPS checks.

## Check a school network

Run `./gradlew :shared:archiveCheck -PallFeeds=true` to search 15 topics, open each topic’s five highest ranked results and check one result per subscription in a second temporary library. Omit `-PallFeeds=true` to skip the extra subscription check. The diagnostic writes `shared/build/reports/archives.md` with links, counts and failures. It does not save publisher text in the report.

For an interactive search smoke test, run `PRESSSHELF_LIVE_QUERY="Ancient Egypt" ./gradlew :desktopApp:test --tests "*LiveSearchTest*" --rerun` in a desktop session. The test enters the query, clicks the first result and looks for its first paragraph. See the [reader audit](PROVIDERS.md#reproduction) for offline and device checks.

For an automated connectivity sample on a development machine, run `./gradlew :shared:preflight`. This explicitly requests the four primary feeds, checks up to two original article links per feed and refreshes the feeds a second time. It runs in memory and writes `shared/build/reports/preflight.md`. The Markdown report contains links, headlines and status information. It stores no article page text. Check the results by hand for classroom suitability. The app does not run this command at startup.

To check the two supplemental subscriptions alongside the four primary feeds, run `./gradlew :shared:preflight -PextendedFeeds=true`. The six-feed check writes `shared/build/reports/preflight-extended.md`. Both reports preserve the same 15 topics in the same order.

For the [complete subscription directory](FEEDS.md), run `./gradlew :shared:preflight -PallFeeds=true`. This checks every built-in feed in a temporary library and writes `shared/build/reports/preflight-all.md`. Your own subscriptions are unaffected.

## Network and file problems

| Symptom | What to check |
| --- | --- |
| HTTP 403, a login page or a content filter | Check the original in a browser on the same network. Ask school IT to confirm access. Turn off an unavailable source or try another permitted feed. |
| Certificate or proxy error | Confirm the clock and school proxy settings. The desktop launcher enables system proxy discovery. The bundled Java runtime uses its own certificate store by default. IT can supply an approved JSSE trust store or configure the bundled Windows provider to read `Windows-ROOT`. Keep TLS verification enabled. |
| Refresh stalls | The client allows four simultaneous requests, an 8 s connection timeout, a 12 s socket timeout and a 25 s overall deadline per feed. A slow publisher can fail while the others finish. |
| Invalid or empty feed | Use UTF-8 RSS or Atom over HTTPS. The reader rejects DTDs, external entities, feeds above 4 MiB, more than 1,000 items and documents nested beyond 48 elements. A response without a usable title and web link cannot replace a good snapshot. |
| Preview filter finds nothing | A source needs explicit permission for summaries and another successful refresh. Full content fields, long descriptions and empty summaries are excluded. |
| TXT import rejected | Check the 1 MiB file size, encoding and text type. Split long readings into separate lessons. The editor rejects changes over its field limits and keeps the previous text. |
| Missing characters in Word or WPS | Check the device's fonts for the target script. The DOCX styles request a CJK font for East Asian text. The reader may substitute an installed font. |
| Android update rejected | Compare the application ID and signing certificate. Retain the existing install if you still need its drafts. Ask the builder for an update signed with the same key. |

## Code map

- `shared/src/commonMain` contains the model, retained feed metadata, SQLite FTS5 ranking, editor state, rights boundary, search providers, document XML and Compose/Miuix UI.
- `shared/src/jvmSharedMain` contains JVM and Android implementations of the Ktor/OkHttp client, SAX reader, URL and date handling, TXT decoder and DOCX ZIP writer.
- `desktopApp` owns the desktop window, browser launch, native dialogs and packaging. `androidApp` owns the activity, retained view model and system document picker.
- `checks/docx` is an optional verification program. `checks/android-emulator.sh` targets a disposable GitHub-hosted Linux runner and sets up an Android 16 emulator. For a local device, use the connected test commands above.
