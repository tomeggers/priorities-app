# Prioritise

A task manager app for Android built with Jetpack Compose. Keeps things simple — no accounts, no sync, no cloud. Everything lives on your device.

## Features

- **Smart Plan** — picks the best tasks to tackle based on your available time, due dates, and priorities
- **Task timer** — built-in stopwatch that logs time spent on each task
- **Reminders** — exact alarms that survive device reboots
- **Recurring tasks** — daily, weekly, monthly, or yearly with automatic next-occurrence creation
- **Subtasks** — break bigger tasks into steps
- **Categories & priorities** — Work, Personal, Health, Learning, Other with High/Medium/Low priority
- **Stats & history** — completion streak, weekly activity chart, time logged, undo accidental completions
- **Dark mode** — follows system theme or pin light/dark from settings

## Tech stack

- Kotlin + Jetpack Compose
- Room (SQLite) for local storage
- WorkManager for background inactivity checks
- AlarmManager for exact reminders
- Foreground service for the task timer

## Building

Just open in Android Studio and hit run. No API keys or external services needed.

Requires Android 8.0+ (API 26).

> **Note:** Release signing keys are not included in this repo. If you want to build a signed release APK you'll need to set up your own `keystore.properties` and keystore file.

## Screenshots

_Coming soon_
