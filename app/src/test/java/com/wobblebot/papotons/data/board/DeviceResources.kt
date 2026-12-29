package com.wobblebot.papotons.data.board

import android.content.res.Configuration
import android.content.res.Resources
import io.mockk.every
import io.mockk.mockk

internal const val TABLET_SMALLEST_WIDTH_DP = 800
internal const val PHONE_SMALLEST_WIDTH_DP = 411

/** The resources of a device: its smallest width picks a new user's vocabulary. */
internal fun deviceResources(smallestScreenWidthDp: Int): Resources {
    val deviceConfiguration = mockk<Configuration>().also { it.smallestScreenWidthDp = smallestScreenWidthDp }
    return mockk { every { configuration } returns deviceConfiguration }
}
