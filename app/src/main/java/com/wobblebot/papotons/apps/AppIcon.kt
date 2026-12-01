package com.wobblebot.papotons.apps

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale

/** An app's icon by package name. Without a provider, no icon. */
val LocalAppIcons = staticCompositionLocalOf<(String) -> ImageBitmap?> { { null } }

/** Decodes on demand the icon of a displayed app. Without a provider, nothing. */
val LocalAppIconLoader = staticCompositionLocalOf<suspend (String) -> Unit> { {} }

/** An app's name by package name, read again at each resume. Without a provider, none. */
val LocalAppLabels = staticCompositionLocalOf<(String) -> String?> { { null } }

/** What Android lets launch, read again at each resume. Without a provider (previews, tests), everything is available. */
val LocalAppAvailability = staticCompositionLocalOf<(AppLink) -> AppAvailability> { { AppAvailability.Available } }

/** The launcher's name, or the package of an app that is no longer installed. */
@Composable
internal fun appName(packageName: String): String = LocalAppLabels.current(packageName) ?: packageName

/** Like a pictogram: room held before decoding, decoded on demand. */
@Composable
internal fun AppIcon(packageName: String, modifier: Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val image = LocalAppIcons.current(packageName)
        val load = LocalAppIconLoader.current
        // Restarted if the icon leaves the bounded cache while it is on screen.
        LaunchedEffect(packageName, image == null) { if (image == null) load(packageName) }
        if (image != null) Image(bitmap = image, contentDescription = null, modifier = Modifier.aspectRatio(1f), contentScale = ContentScale.Fit)
    }
}
