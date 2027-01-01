# Data Pace

A small offline Android app and a 2×1 home-screen widget for a fixed pool of mobile data. It is designed for a Samsung Galaxy S24 on an Indian prepaid plan. The main number answers **how much can I use today?**

**[Download the release APK](https://github.com/afreenpoly/data-pace/releases/latest/download/DataPace.apk)** · [Release notes and checksums](https://github.com/afreenpoly/data-pace/releases/latest) · [Android checks](https://github.com/afreenpoly/data-pace/actions/workflows/android.yml)

Requires Android 12 or later. The release APK uses a persistent signing key. The earlier 1.0 test APK and the temporary GitHub Actions builds have different signing identities. Android will reject an update signed with a different key. If you installed the old test build, record your total MB, duration and exact recharge time before uninstalling it. Uninstalling deletes the saved plan and removes its widget. Install the release, re-enter the original plan and grant Usage Access again.

## Try it

Open [the offline simulator](design/DataPace-Preview.html) in a browser. Move **Used today** or choose **Edit plan**, then tap **Next day** to see the new budget. It starts with 50 MB used on a 7,000 MB plan and uses fictional readings. Changes stay in the current tab until reload.

## Set up the Android app

1. Open **Data Pace → Set up plan**. Choose 6 GB or 7 GB, or enter a custom total in MB. Include a bonus only if it expires with your main pack.
2. Enter the number of valid days, usually **84**, and your actual activation date and time in India. The default time is midnight. For a recharge that started at noon, set 12:00. An existing plan can start in the past.
3. Save, then choose **Open usage settings → Data Pace** and allow Usage Access. Return to the app. Android handles this as special access. A managed device or system setting may restrict it.
4. On the home screen, touch and hold an empty area, open **Widgets**, search for **Data Pace**, and add the 2×1 widget. The launcher controls the exact dimensions. Widen it if you prefer larger text.
5. Tap the widget to open and refresh. Tap the moon or sun to change the app theme. Tap the update time for measurement details.

After a recharge, **Edit plan** updates the total and dates. You can keep the existing start date when your operator adds a bonus with the same expiry. The app never assumes an automatic renewal.

## How the daily budget works

1 GB = 1,000 MB and 1 MB = 1,000,000 bytes. The first calendar date counts as day one, even for a midday recharge. An 84-day plan starting 1 January 2027 ends at the end of 25 March 2027 in India.

- Today's budget is the unused quota at the start of today divided by remaining days, including today.
- Left today equals today's budget minus today's mobile usage. An overage appears in amber as **Over today**, even if the plan is also empty.
- Tomorrow's estimate divides the current balance by the number of days after today. It assumes no further use today.
- On the final day all remaining data is available. An exhausted plan shows zero balance. No plan balance can go negative.

| Total over 84 days | First budget | Used on day 1 | Left today | Day 2 if you stop |
| --- | ---: | ---: | ---: | ---: |
| 6,000 MB | 71.43 MB | 50 MB | 21.43 MB | 71.69 MB |
| 6,300 MB | 75.00 MB | 50 MB | 25.00 MB | 75.30 MB |
| 7,000 MB | 83.33 MB | 50 MB | 33.33 MB | 83.73 MB |
| 6,300 MB | 75.00 MB | 100 MB | 25 MB over | 74.70 MB |

The app recalculates from Android's history whenever it reads usage. It works after missed days without a midnight job. The calculation retains bytes until division. Display rounding never affects the next day's quota. Days use Asia/Kolkata throughout.

## What the numbers mean

- Usage Access allows broad access to device usage statistics. This app asks Android only for the sum of mobile downloads and uploads, using NetworkStatsManager. No Internet, contacts, phone state or location permission is declared. The app saves the plan in private preferences and does not send readings anywhere.
- The device total covers **all mobile SIMs**. Ordinary Wi-Fi is excluded. Airtel is a label for your plan. The app does not authenticate with Airtel or filter traffic by SIM.
- When Usage Access is denied or revoked, the next refresh shows an access prompt. Missing or inconsistent readings show a retry message. Android can delay or approximate usage, especially near activation or midnight. A new phone or reset history can omit past consumption. Operator rounding, zero-rated data, unlimited 5G and bonus packs with separate validity can also change the billed balance. Verify important limits with Airtel.
- Refresh is requested on resume, manual refresh, plan save, widget placement, every minute while the app is visible, and about every 30 minutes for the widget. Android may defer background updates. The timestamp is the query time in IST. Opening the widget requests a new query. No continuous background service runs.
- The app is a budgeting guide. It cannot block data use or enforce the daily limit.

## Build and verify

Use JDK 21, Android SDK Platform 35 and Build Tools 35.0.0. Set `JAVA_HOME` and `ANDROID_HOME` to those installations. The Gradle 8.11.1 wrapper is included. Android Studio can open the folder containing settings.gradle. The project uses Java 17 language compatibility and native Android views, with no third-party runtime libraries.

Windows PowerShell

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleRelease
```

macOS or Linux

```bash
bash ./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

The debug build is written to `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions runs the same checks, verifies the debug signature and retains that APK for seven days. Use the signed release linked above for ongoing use.

### Signing a release on Windows

Run `./scripts/Sign-Release.ps1` in PowerShell after `assembleRelease` to reuse the local signing identity. It checks alignment, signs the unsigned release and verifies `app/build/outputs/apk/release/DataPace.apk`. Compare its certificate SHA-256 with the previous release before uploading.

Only for a new, independent signing identity, pass `-CreateKey` once. The script stores the password-protected keystore and a Windows DPAPI-encrypted password under `%LOCALAPPDATA%\DataPace\Signing`. Keep them outside Git. Back up the signing identity securely before changing PCs or resetting Windows. The encrypted password depends on the original Windows user profile. A new signing key cannot update existing installations.

## Project map

| File | Purpose |
| --- | --- |
| Plan.java and Budget.java | Activation, dates, precise amounts, daily allowance and rollover |
| Tracker.java and Reading.java | Asynchronous Android mobile totals and access states |
| MainActivity.java, Dial.java, Ui.java and PlanEditor.java | Single screen, theme, gauge and plan form |
| PaceWidget.java and res/layout/widget_pace.xml | Compact RemoteViews with adaptive sizes |
| BudgetTest.java and ReadingTest.java | Budget maths, day changes, simulated access changes and unavailable readings |

## S24 checks

- Test initial setup, declining access and returning after granting it. Revoking access should replace numbers with an access prompt on refresh.
- With only one mobile SIM enabled, compare the same date range with Samsung's data usage view. Test with Wi-Fi alone, then normal cellular activity. Allow for Android's delayed records.
- Check the compact widget with your chosen launcher grid, light and dark modes, large text and display zoom. Tap it to refresh after phone sleep and after midnight.
- Confirm a past recharge, a future start and an expired plan. Check that changing a bonus without changing the start time preserves usage.

### Android references

- [Mobile usage summaries and subscriber restrictions](https://developer.android.com/reference/android/app/usage/NetworkStatsManager)
- [Usage access settings](https://developer.android.com/reference/android/provider/Settings#ACTION_USAGE_ACCESS_SETTINGS)
- [Widget refresh constraints](https://developer.android.com/develop/ui/views/appwidgets/advanced)
- [Widget sizing](https://developer.android.com/develop/ui/views/appwidgets/layouts)
- [Why phone and operator totals may differ](https://support.google.com/pixelphone/answer/2819524?hl=en-in)
