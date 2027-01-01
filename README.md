# Data Pace

A small offline Android app and 2×1 home-screen widget for prepaid mobile data. Use one pool for the whole recharge or a fresh allowance each day. Designed for a Samsung Galaxy S24, the main number answers **how much can I use today?**

**[Download the release APK](https://github.com/afreenpoly/data-pace/releases/latest/download/DataPace.apk)** · [Release notes and checksums](https://github.com/afreenpoly/data-pace/releases/latest) · [Android checks](https://github.com/afreenpoly/data-pace/actions/workflows/android.yml)

Requires Android 12 or later. Install the signed release over v1.0.1 to keep your saved plan and widget. The earlier 1.0 test APK and temporary GitHub Actions builds have different signing identities. Android will reject an update signed with a different key. Uninstalling deletes the plan and removes its widget, so record the details first if you switch from a test build.

## Try it

Open [the offline simulator](design/DataPace-Preview.html) in a browser. Change **Widget opacity**, move **Used today** or choose **Edit plan**, then tap **Next day** to see the new budget. The simulator uses fictional readings. Changes stay in the current tab until reload.

## Set up the Android app

1. Open **Set up plan** or **Edit plan**. Choose **Total data** for a fixed pool or **Per day** for a daily allowance. Enter GB with up to three decimal places. For 1.5 GB each day, enter **1.5** under **Per day**.
2. Set the original recharge date and time in India, then choose **End date** or enter **Validity (days)**. Changing either updates the other. Both dates count, so a plan that ends on the recharge date lasts one day.
3. If you know the current balance, fill in **Data left now (GB)**. For example, with 5.6 GB left on a 7 GB recharge, enter **7** under **Total GB** and **5.6** under **Data left now**. On a daily plan, enter only what remains today. Leave this field blank to use Android history.
4. Save, then choose **Open usage settings → Data Pace** and allow Usage Access. Return to the app. Android handles this as special access. A managed device or system setting may restrict it.
5. On the home screen, touch and hold an empty area, open **Widgets**, search for **Data Pace**, and add the 2×1 widget. The launcher controls the exact dimensions. Widen it if you prefer larger text.
6. In **Widget appearance**, preview the black capsule and adjust background opacity from 0 to 100% for all widgets. The label, amount and ring stay visible. Blue shows the share left today, gray shows the share used and amber marks an overage. Tap the widget to refresh. Tap the update time in the app for measurement details.

To correct a balance, enter a fresh amount in **Edit plan**. Saving other edits with **Keep** checked preserves the original measurement. Uncheck it to return to Android history. A new activation time or a different plan type clears the old measurement. The app never assumes an automatic renewal.

## How the daily budget works

1 GB = 1,000 MB and 1 MB = 1,000,000 bytes. The first calendar date counts as day one, even for a midday recharge. An 84-day plan starting 1 January 2027 ends at the end of 25 March 2027 in India.

**Per day** gives you the full quota each day at midnight IST. Unused data and overages do not carry over. On the activation date, tracking begins at the recharge time. A manual balance applies only until the next reset.

**Total data** spreads one pool over the recharge.

- Today's budget is the unused quota at the start of today divided by remaining days, including today. When you enter a balance mid-day, the app divides that amount across the days left and shows usage since the entry. With 5,600 MB and 70 days left, today's new budget is 80 MB.
- Left today equals today's budget minus today's mobile usage. An overage appears in amber as **Over today**, even if the plan is also empty.
- Tomorrow's estimate divides the current balance by the number of days after today. It assumes no further use today.
- On the final day all remaining data is available. An exhausted plan shows zero balance. No plan balance can go negative.

| Total over 84 days | First budget | Used on day 1 | Left today | Day 2 if you stop |
| --- | ---: | ---: | ---: | ---: |
| 6,000 MB | 71.43 MB | 50 MB | 21.43 MB | 71.69 MB |
| 6,300 MB | 75.00 MB | 50 MB | 25.00 MB | 75.30 MB |
| 7,000 MB | 83.33 MB | 50 MB | 33.33 MB | 83.73 MB |
| 6,300 MB | 75.00 MB | 100 MB | 25 MB over | 74.70 MB |

Android’s network statistics service accepts time ranges even when Samsung Settings displays an entire billing month. The app requests today’s mobile usage and, for a pooled plan, cumulative usage since activation. A manual entry stores an Android counter for the entry time and subtracts it from later readings with the same starting point. This avoids deducting earlier usage twice. If access is granted later, the app requests the historical counter at the saved time on its first successful read. The estimate depends on the history Android retains.

The app recalculates after missed days without a midnight job. It retains bytes until division. Display rounding never affects the next day's quota. Days use Asia/Kolkata throughout.

## What the numbers mean

- Usage Access allows broad access to device usage statistics. This app asks Android only for the sum of mobile downloads and uploads, using NetworkStatsManager. No Internet, contacts, phone state or location permission is declared. The app saves the plan in private preferences and does not send readings anywhere.
- The device total covers **all mobile SIMs**. Ordinary Wi-Fi is excluded. Vi (Vodafone Idea) is the plan label. The app has no carrier login or SIM filter.
- When Usage Access is denied or revoked, the next refresh shows an access prompt. Missing or inconsistent readings show a retry message. Android can delay or approximate usage, especially near activation or midnight. A new phone or reset history can omit past consumption. Operator rounding, free usage, unlimited 5G, weekend rollover and bonus packs with separate validity can also change the billed balance. Verify important limits with Vi and enter an updated balance when needed.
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
| MainActivity.java, Dial.java, Ui.java, PlanEditor.java and PlanInput.java | Dashboard, theme, gauge, plan form and input validation |
| PaceWidget.java, WidgetAppearance.java and res/layout/widget_pace.xml | Adaptive RemoteViews, preview and opacity controls |
| BudgetTest.java, ReadingTest.java and PlanInputTest.java | Budget maths, plan edits, day changes, simulated access changes and unavailable readings |

## S24 checks

- Test initial setup, declining access and returning after granting it. Revoking access should replace numbers with an access prompt on refresh.
- With only one mobile SIM enabled, compare the same date range with Samsung's data usage view. Test with Wi-Fi alone, then normal cellular activity. Allow for Android's delayed records.
- Check the compact widget with your chosen launcher grid, light and dark modes, large text and display zoom. Tap it to refresh after phone sleep and after midnight.
- Confirm a past recharge, a future start and an expired plan. Enter a balance, save again without changing it and check that usage has only been deducted once.
- Check 0%, 50% and 100% widget opacity after a refresh. Confirm a daily pack resets at midnight IST, including after the previous day’s allowance is exhausted.

### Android references

- [Mobile usage summaries and subscriber restrictions](https://developer.android.com/reference/android/app/usage/NetworkStatsManager)
- [Usage access settings](https://developer.android.com/reference/android/provider/Settings#ACTION_USAGE_ACCESS_SETTINGS)
- [Widget refresh constraints](https://developer.android.com/develop/ui/views/appwidgets/advanced)
- [Widget sizing](https://developer.android.com/develop/ui/views/appwidgets/layouts)
- [Why phone and operator totals may differ](https://support.google.com/pixelphone/answer/2819524?hl=en-in)
