# Day Kozid

Offline-first Android daily planner with a white-and-green interface.

## MVP features
- Create independent tasks, including duplicate titles at different times.
- Save tasks locally on the device.
- Mark tasks complete and delete tasks.
- Repeat daily, every other day, on weekdays, weekly, or monthly.
- Move overdue unfinished tasks to today while retaining their original date.
- View completion totals and a seven-day summary.
- Schedule local reminder notifications.
- Build a debug APK through GitHub Actions.

## APK build
GitHub Actions runs on pushes to `main` and by manual dispatch. The `daykozid-apk` artifact contains `daykozid.apk`.

Application ID: `com.moviqstudio.daykozid`
