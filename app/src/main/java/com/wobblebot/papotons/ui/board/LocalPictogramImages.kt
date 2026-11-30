package com.wobblebot.papotons.ui.board

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import com.wobblebot.papotons.apps.AppAvailability
import com.wobblebot.papotons.domain.AppLink

/** L'image d'un picto par son identifiant. Sans fournisseur (aperçus, tests), aucune image. */
val LocalPictogramImages = staticCompositionLocalOf<(Long) -> ImageBitmap?> { { null } }

/** Décode à la demande un picto téléchargé que la case affiche. Sans fournisseur, rien. */
val LocalPictogramLoader = staticCompositionLocalOf<suspend (Long) -> Unit> { {} }

/** L'image d'une photo de case par son nom de fichier. Sans fournisseur, aucune image. */
val LocalPhotoImages = staticCompositionLocalOf<(String) -> ImageBitmap?> { { null } }

/** Décode à la demande la photo qu'une case affiche. Sans fournisseur, rien. */
val LocalPhotoLoader = staticCompositionLocalOf<suspend (String) -> Unit> { {} }

/** L'icône d'une appli par son nom de paquet. Sans fournisseur, aucune icône. */
val LocalAppIcons = staticCompositionLocalOf<(String) -> ImageBitmap?> { { null } }

/** Décode à la demande l'icône d'une appli qu'une page affiche. Sans fournisseur, rien. */
val LocalAppIconLoader = staticCompositionLocalOf<suspend (String) -> Unit> { {} }

/** Le nom d'une appli par son nom de paquet, relu à chaque reprise. Sans fournisseur, aucun. */
val LocalAppLabels = staticCompositionLocalOf<(String) -> String?> { { null } }

/** Ce qu'Android laisse lancer, relu à chaque reprise. Sans fournisseur (aperçus, tests), tout est disponible. */
val LocalAppAvailability = staticCompositionLocalOf<(AppLink) -> AppAvailability> { { AppAvailability.Available } }
