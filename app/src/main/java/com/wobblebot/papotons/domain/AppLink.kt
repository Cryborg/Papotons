package com.wobblebot.papotons.domain

import androidx.compose.runtime.Immutable

const val ONE_HOUR_MINUTES = 60

/** The usage times an app can carry, in minutes. */
val APP_MINUTES_RANGE = 1..ONE_HOUR_MINUTES

/** The time of a newly added app, to be changed afterwards. */
const val DEFAULT_APP_MINUTES = 15

/** Android names no package beyond this length. */
private const val MAX_APP_PACKAGE_LENGTH = 255

private val APP_PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

/**
 * The apps page is a fixed grid whatever the screen, so an app keeps its place from one screen to
 * another. It holds a user's whole list.
 */
const val APPS_PAGE_ROWS = 3
const val APPS_PAGE_COLUMNS = 4
const val MAX_APPS_PER_PROFILE = APPS_PAGE_ROWS * APPS_PAGE_COLUMNS

/** An app (its package) the child can open from the bottom bar, for [minutes]. */
@Immutable
data class AppLink(val packageName: String, val minutes: Int)

/**
 * What the database and the backup accept: a well-formed package and a time in [APP_MINUTES_RANGE].
 * One rule for writing, export, restore and the recovery of a damaged copy.
 */
fun isValidApp(packageName: String, minutes: Int): Boolean =
    packageName.length <= MAX_APP_PACKAGE_LENGTH && APP_PACKAGE_NAME.matches(packageName) && minutes in APP_MINUTES_RANGE
