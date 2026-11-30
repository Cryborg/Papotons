package com.wobblebot.papotons.apps

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.wobblebot.papotons.data.plusEvictingOldest
import com.wobblebot.papotons.domain.AppLink
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.Collator
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

private const val TAG = "InstalledApps"

/** Assez pour une grande case sur tablette, sans garder l'icône en pleine définition. */
private const val ICON_SIZE_DP = 96

@Immutable
data class InstalledApp(val packageName: String, val label: String)

/** Ce qu'Android laisse lancer, relu à chaque reprise de Papotons (une appli s'installe ou part entre-temps). */
@Immutable
private data class LaunchConditions(val installedLabels: Map<String, String>?, val canDrawOverlays: Boolean, val isKioskLocked: Boolean)

/**
 * Les applis du lanceur (visibles par la requête `<queries>` du manifeste, sans
 * `QUERY_ALL_PACKAGES`), leurs icônes et ce qui permet d'en lancer une. Rien ne quitte l'appareil.
 */
@Singleton
class InstalledApps @Inject constructor(@ApplicationContext private val context: Context) {
    private var conditions by mutableStateOf(LaunchConditions(installedLabels = null, canDrawOverlays = false, isKioskLocked = false))
    private var icons by mutableStateOf<Map<String, ImageBitmap>>(emptyMap())
    private val iconMutex = Mutex()

    /** Les applis qu'un adulte peut choisir, triées par nom, Papotons exclue. */
    suspend fun launchable(): ImmutableList<InstalledApp> = withContext(Dispatchers.IO) {
        val packageManager = context.packageManager
        val collator = Collator.getInstance()
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(packageManager).toString()) }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedWith(compareBy(collator) { it.label })
            .toImmutableList()
    }

    suspend fun refresh() {
        val installed = launchable().associate { it.packageName to it.label }
        conditions = LaunchConditions(
            installedLabels = installed,
            canDrawOverlays = Settings.canDrawOverlays(context),
            isKioskLocked = context.getSystemService(ActivityManager::class.java).lockTaskModeState == ActivityManager.LOCK_TASK_MODE_LOCKED,
        )
    }

    /** Avant la première lecture, une appli est supposée installée : la marque « indisponible » ne clignote pas au démarrage. */
    fun availability(app: AppLink): AppAvailability = conditions.let {
        appAvailability(isInstalled = it.installedLabels?.containsKey(app.packageName) ?: true, it.canDrawOverlays, it.isKioskLocked)
    }

    /** Le nom affiché par le lanceur ; `null` avant la première lecture, ou si l'appli n'est plus installée. */
    fun label(packageName: String): String? = conditions.installedLabels?.get(packageName)

    fun canDrawOverlays(): Boolean = conditions.canDrawOverlays

    /** `null` si l'appli n'est plus installée (ou n'a plus d'activité de lancement). */
    fun launchIntent(packageName: String): Intent? = context.packageManager.getLaunchIntentForPackage(packageName)

    fun icon(packageName: String): ImageBitmap? = icons[packageName]

    suspend fun ensureIconLoaded(packageName: String) {
        if (icons.containsKey(packageName)) return
        val icon = withContext(Dispatchers.IO) {
            val sizePx = (ICON_SIZE_DP * context.resources.displayMetrics.density).roundToInt()
            try {
                context.packageManager.getApplicationIcon(packageName).toBitmap(sizePx, sizePx).asImageBitmap()
            } catch (exception: PackageManager.NameNotFoundException) {
                Log.w(TAG, "No icon: $packageName is not installed", exception)
                null
            }
        } ?: return
        iconMutex.withLock { icons = icons.plusEvictingOldest(packageName, icon) }
    }
}
