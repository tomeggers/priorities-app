# ──────────────────────────────────────────────────────────────────────────────
# Enums persisted as their .name string in Room DB or SharedPreferences
#
# R8 with proguard-android-optimize.txt can rename enum constant fields and,
# in certain optimisation paths, update the name-string argument passed to
# the Enum() constructor. If "HIGH" becomes "a" in the bytecode, every stored
# task reads back as MEDIUM (the getOrDefault fallback) and every recurrence
# rule and theme preference silently disappears. Explicitly keeping each enum
# prevents any of those rename paths.
#
# Affected call-sites:
#   TaskRepository.kt  — priority.name / TaskCategory.name / RecurrenceType.name
#                        stored as TEXT in Room, read back via valueOf()
#   MainActivity.kt    — ThemePreference.name stored in SharedPreferences,
#                        read back via ThemePreference.valueOf()
# ──────────────────────────────────────────────────────────────────────────────
-keep enum nz.ac.canterbury.seng303.priorities.Priority { *; }
-keep enum nz.ac.canterbury.seng303.priorities.TaskCategory { *; }
-keep enum nz.ac.canterbury.seng303.priorities.RecurrenceType { *; }
-keep enum nz.ac.canterbury.seng303.priorities.ui.theme.ThemePreference { *; }

# ──────────────────────────────────────────────────────────────────────────────
# Room — entity and data-holder classes
#
# KSP generates static accessor code rather than runtime reflection for SQL
# operations, so column-access bytecode is renamed consistently by R8.
# However, Room validates the entity schema at database-open time using the
# entity's canonical class name and annotated field names. Keeping these
# classes avoids schema-mismatch exceptions on first launch of a release build
# and future-proofs against Room versions that may use reflection for
# @Embedded / @Relation field resolution.
# ──────────────────────────────────────────────────────────────────────────────
-keep class nz.ac.canterbury.seng303.priorities.database.TaskEntity { *; }
-keep class nz.ac.canterbury.seng303.priorities.database.SubtaskEntity { *; }
-keep class nz.ac.canterbury.seng303.priorities.database.TaskWithSubtasks { *; }
-keep class nz.ac.canterbury.seng303.priorities.database.TaskDatabase { *; }

# ──────────────────────────────────────────────────────────────────────────────
# WorkManager — worker class instantiated by class name via reflection
#
# WorkManager persists the worker class name as a string in its own internal
# Room database and re-instantiates it via Class.forName() after process death.
# If R8 renames InactivityWorker, the periodic inactivity check silently stops
# running after the first device restart or process kill.
#
# Note: Activities, Services, and BroadcastReceivers declared in
# AndroidManifest.xml are already kept automatically by the AGP manifest-
# based keep rules, so ReminderReceiver, BootReceiver, TimerService, and
# MainActivity do not need explicit rules here.
# ──────────────────────────────────────────────────────────────────────────────
-keep class nz.ac.canterbury.seng303.priorities.InactivityWorker { *; }

# ──────────────────────────────────────────────────────────────────────────────
# Stack-trace readability
#
# Preserving source file names and line numbers allows crash reports from
# Play Console (and any future crash reporter) to show exact file + line
# without requiring a separately uploaded mapping file for every release.
# (-renamesourcefileattribute is intentionally omitted: it would replace every
#  real filename with the literal string "SourceFile", defeating this rule.)
# ──────────────────────────────────────────────────────────────────────────────
-keepattributes SourceFile,LineNumberTable
