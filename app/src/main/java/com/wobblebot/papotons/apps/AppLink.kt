package com.wobblebot.papotons.apps

import androidx.compose.runtime.Immutable

const val ONE_HOUR_MINUTES = 60

/** The usage times an app can carry, in minutes. */
val APP_MINUTES_RANGE = 1..ONE_HOUR_MINUTES

/** The time of a newly added app, to be changed afterwards. */
const val DEFAULT_APP_MINUTES = 15

/** Android names no package beyond this length. */
private const val MAX_APP_PACKAGE_LENGTH = 255

private val APP_PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

/** A short list the child takes in at a glance; the backups refuse more. */
const val MAX_APPS_PER_PROFILE = 12

/** An app (its package) the child opens from the bottom bar, for [minutes] a day spread over several launches. */
@Immutable
data class AppLink(val packageName: String, val minutes: Int)

/**
 * What the database and the backup accept: a well-formed package and a time in [APP_MINUTES_RANGE].
 * One rule for writing, export, restore and the recovery of a damaged copy.
 */
fun isValidApp(packageName: String, minutes: Int): Boolean =
    packageName.length <= MAX_APP_PACKAGE_LENGTH && APP_PACKAGE_NAME.matches(packageName) && minutes in APP_MINUTES_RANGE
