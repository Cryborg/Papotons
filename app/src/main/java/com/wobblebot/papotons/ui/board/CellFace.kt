package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.wobblebot.papotons.R
import com.wobblebot.papotons.apps.AppAvailability
import com.wobblebot.papotons.domain.AppLink
import com.wobblebot.papotons.domain.Picture

private val CELL_CONTENT_PADDING = 6.dp
// Case basse (téléphone couché) : chaque dp de marge est pris au picto.
private val LOW_CELL_CONTENT_PADDING = 3.dp
private val LOW_CELL_MAX_HEIGHT = 56.dp
// Case au moins aussi large que ce rapport à sa hauteur : picto à gauche et libellé à droite (dessus, le
// picto n'aurait que quelques dp de haut). L'accueil d'une tablette de 1280 × 800 dp couchée reste en dessous.
private const val WIDE_CELL_RATIO = 2f
private val PHOTO_SHAPE = RoundedCornerShape(6.dp)
// Dossier : icône au-dessus du libellé (texte seul, devant lui en case large) ou marque dans le coin,
// au-dessus du picto qui descend d'autant. En case large, pas de marque : le contour épais suffit, et la
// marque devant le picto prenait au libellé le quart de sa largeur : « Nourriture » y rapetissait nettement.
private val FOLDER_ICON_SIZE = 20.dp
// Une case Appli a toujours sa marque dans le coin : elle a toujours une image (la sienne ou l'icône de l'appli).
private val CORNER_MARK_SIZE = 16.dp

// Picto et libellé : parts fixes de la case.
internal const val PICTOGRAM_WEIGHT = 0.68f
internal const val LABEL_WEIGHT = 0.32f

// Libellé
// Bas : un mot rapetissé reste un mot, un mot coupé (« finish… ») n'en est plus un. Le plancher grossit
// avec la police système ; il n'est atteint que dans les cases étroites du téléphone (MVP-8).
private val LABEL_MIN_FONT_SIZE = 8.sp
internal val LABEL_MAX_FONT_SIZE = 40.sp
// Sous un picto, un plafond bas : les mots courts ont tous la même taille (une grille régulière se
// lit mieux), seuls les longs rapetissent.
private val PICTOGRAM_LABEL_MAX_FONT_SIZE = 22.sp
// Pas de 2 sp : deux fois moins de mesures de texte par case qu'au pas de 1 sp, à chaque changement de grille.
private val LABEL_FONT_STEP = 2.sp
private const val LABEL_MIN_LINES = 1
private const val LABEL_MAX_LINES = 2
private val LABEL_LINE_HEIGHT = 1.15.em

/** Repères des tests : l'image d'un picto, la marque d'un dossier, celles d'une case Appli. */
const val PICTOGRAM_TEST_TAG = "pictogram"
const val FOLDER_MARK_TEST_TAG = "folder_mark"
const val APP_MARK_TEST_TAG = "app_mark"
const val APP_UNAVAILABLE_MARK_TEST_TAG = "app_unavailable_mark"

/** Le dessin commun aux cases d'une grille, décidé par leur taille commune : la grille reste régulière. */
@Immutable
internal data class CellFaceLayout(val isWide: Boolean, val contentPadding: Dp)

internal fun cellFaceLayout(cellSize: DpSize): CellFaceLayout = CellFaceLayout(
    isWide = cellSize.height > 0.dp && cellSize.width >= cellSize.height * WIDE_CELL_RATIO,
    contentPadding = if (cellSize.height < LOW_CELL_MAX_HEIGHT) LOW_CELL_CONTENT_PADDING else CELL_CONTENT_PADDING,
)

/** Posé par [CellGridBox] ; ailleurs, le dessin d'une case haute. */
internal val LocalCellFaceLayout = staticCompositionLocalOf { CellFaceLayout(isWide = false, contentPadding = CELL_CONTENT_PADDING) }

/**
 * Le dessin d'une case, dans la grille comme dans la page des formes : picto (ou photo) et libellé à
 * leurs parts fixes, ou libellé seul. Un dossier y ajoute sa marque ; une case Appli aussi, et montre
 * l'icône de l'appli faute d'autre image.
 */
@Composable
internal fun CellFace(label: String, picture: Picture?, isFolder: Boolean = false, app: AppLink? = null) {
    val layout = LocalCellFaceLayout.current
    val hasFolderMark = isFolder && picture != null && !layout.isWide
    val hasCornerMark = app != null || hasFolderMark
    // fillMaxSize : sans lui, le contenu d'une case en texte seul se colle en haut à gauche.
    Box(modifier = Modifier.fillMaxSize()) {
        if (layout.isWide && (picture != null || app != null || isFolder)) {
            WideCellFace(label, picture, app, hasCornerMark, layout.contentPadding)
        } else {
            TallCellFace(label, picture, isFolder, app, hasCornerMark, layout.contentPadding)
        }
        val markModifier = Modifier
            .align(Alignment.TopStart)
            .padding(layout.contentPadding)
            .size(CORNER_MARK_SIZE)
        if (app != null) {
            AppMark(isAvailable = LocalAppAvailability.current(app) == AppAvailability.Available, markModifier)
        } else if (hasFolderMark) {
            FolderIcon(markModifier.testTag(FOLDER_MARK_TEST_TAG))
        }
    }
}

@Composable
private fun TallCellFace(label: String, picture: Picture?, isFolder: Boolean, app: AppLink?, hasCornerMark: Boolean, contentPadding: Dp) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (picture != null || app != null) {
            // Parts fixes : la taille adaptative du libellé ne peut pas écraser le picto,
            // et la place est réservée avant même que l'image ne soit décodée.
            val imageModifier = Modifier
                .weight(PICTOGRAM_WEIGHT)
                .fillMaxWidth()
                .then(if (hasCornerMark) Modifier.clearOfCornerMark() else Modifier)
            CellImage(picture, app, imageModifier)
            CellLabel(label, PICTOGRAM_LABEL_MAX_FONT_SIZE, Modifier.weight(LABEL_WEIGHT).fillMaxWidth())
        } else {
            if (isFolder) FolderIcon(Modifier.size(FOLDER_ICON_SIZE))
            CellLabel(label, LABEL_MAX_FONT_SIZE, Modifier)
        }
    }
}

/**
 * Case large : l'image carrée à gauche, à toute la hauteur, après la marque d'une case Appli (ou l'icône d'un
 * dossier sans image) ; le libellé dans le reste. Dessus, l'icône ne laisserait presque rien au mot.
 */
@Composable
private fun WideCellFace(label: String, picture: Picture?, app: AppLink?, hasCornerMark: Boolean, contentPadding: Dp) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .then(if (hasCornerMark) Modifier.padding(start = CORNER_MARK_SIZE) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (picture != null || app != null) {
            CellImage(picture, app, Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
        } else {
            FolderIcon(Modifier.size(FOLDER_ICON_SIZE))
        }
        CellLabel(label, PICTOGRAM_LABEL_MAX_FONT_SIZE, Modifier.weight(1f).fillMaxHeight())
    }
}

/** Le picto ou la photo de la case, sinon l'icône de son appli. */
@Composable
private fun CellImage(picture: Picture?, app: AppLink?, modifier: Modifier) {
    if (picture != null) CellPicture(picture, modifier) else if (app != null) AppIcon(app.packageName, modifier)
}

/** Comme un picto : place tenue avant le décodage, décodée à la demande. */
@Composable
private fun AppIcon(packageName: String, modifier: Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val image = LocalAppIcons.current(packageName)
        val load = LocalAppIconLoader.current
        // Relancé si l'icône sort du cache borné pendant qu'elle est à l'écran.
        LaunchedEffect(packageName, image == null) { if (image == null) load(packageName) }
        if (image != null) Image(bitmap = image, contentDescription = null, modifier = Modifier.aspectRatio(1f), contentScale = ContentScale.Fit)
    }
}

/** Indisponible : barrée, en couleur d'erreur (et dite par TalkBack, la couleur seule ne porte rien). */
@Composable
private fun AppMark(isAvailable: Boolean, modifier: Modifier) {
    if (isAvailable) {
        Icon(painter = painterResource(R.drawable.ic_open_in_new), contentDescription = null, modifier = modifier.testTag(APP_MARK_TEST_TAG))
    } else {
        Icon(
            painter = painterResource(R.drawable.ic_block),
            contentDescription = null,
            modifier = modifier.testTag(APP_UNAVAILABLE_MARK_TEST_TAG),
            tint = MaterialTheme.colorScheme.error,
        )
    }
}

/** L'image d'une case ou d'un mot : picto ARASAAC ou photo de l'adulte. */
@Composable
internal fun CellPicture(picture: Picture, modifier: Modifier) {
    when (picture) {
        is Picture.Pictogram -> Pictogram(picture.id, modifier)
        is Picture.Photo -> Photo(picture.fileName, modifier)
    }
}

/** Comme un picto : place tenue avant le décodage, décodée à la demande. */
@Composable
private fun Photo(fileName: String, modifier: Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val image = LocalPhotoImages.current(fileName)
        val load = LocalPhotoLoader.current
        // Relancé si l'image sort du cache borné pendant qu'elle est à l'écran.
        LaunchedEffect(fileName, image == null) { if (image == null) load(fileName) }
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier
                    .aspectRatio(1f)
                    .clip(PHOTO_SHAPE),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

/** Si [modifier] en fixe la taille, la place du picto est tenue avant le décodage : rien ne bouge à son arrivée. */
@Composable
internal fun Pictogram(pictogramId: Long, modifier: Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // La table des images est un état Compose : le picto se recompose quand elle se remplit.
        val image = LocalPictogramImages.current(pictogramId)
        val load = LocalPictogramLoader.current
        // Relancé si l'image sort du cache borné pendant qu'elle est à l'écran.
        LaunchedEffect(pictogramId, image == null) { if (image == null) load(pictogramId) }
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(PICTOGRAM_TEST_TAG),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

/**
 * Descend l'image d'un dossier ou d'une case Appli sous la marque du coin, seulement s'il la toucherait : dans une case
 * plate (accueil d'une tablette couchée), le picto carré centré passe à côté, et le descendre l'effaçait presque.
 */
private fun Modifier.clearOfCornerMark() = layout { measurable, constraints ->
    val mark = CORNER_MARK_SIZE.roundToPx()
    val isClearOfMark = constraints.hasBoundedWidth && constraints.hasBoundedHeight && constraints.maxWidth >= constraints.maxHeight + 2 * mark
    val top = if (isClearOfMark) 0 else mark
    val placeable = measurable.measure(constraints.offset(vertical = -top))
    layout(placeable.width, constraints.constrainHeight(placeable.height + top)) { placeable.place(0, top) }
}

@Composable
private fun FolderIcon(modifier: Modifier) {
    Icon(painter = painterResource(R.drawable.ic_folder), contentDescription = null, modifier = modifier)
}

@Composable
internal fun CellLabel(label: String, maxFontSize: TextUnit, modifier: Modifier) {
    val contentColor = LocalContentColor.current
    val titleStyle = MaterialTheme.typography.titleLarge
    // Interligne proportionnel : celui du style, fixe, ferait chevaucher les lignes agrandies.
    val labelStyle = remember(titleStyle) {
        titleStyle.copy(textAlign = TextAlign.Center, lineHeight = LABEL_LINE_HEIGHT)
    }
    // Autant de lignes que de mots (deux au plus) : un mot seul rapetisse au lieu
    // d'être coupé en deux, ce que la taille adaptative ferait pour remplir la case. Seules les
    // espaces ordinaires comptent : « quoi ? » porte une insécable et reste sur une ligne.
    val maxLines = remember(label) {
        label.split(' ').count { it.isNotBlank() }.coerceIn(LABEL_MIN_LINES, LABEL_MAX_LINES)
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        BasicText(
            text = label,
            style = labelStyle,
            color = { contentColor },
            maxLines = maxLines,
            // Clip et pas Ellipsis : avec Ellipsis, la taille adaptative ne voit qu'un mot trop large,
            // jamais un mot trop haut, et le bas des lettres sortait des cases basses de la tablette.
            overflow = TextOverflow.Clip,
            autoSize = TextAutoSize.StepBased(
                minFontSize = LABEL_MIN_FONT_SIZE,
                maxFontSize = maxFontSize,
                stepSize = LABEL_FONT_STEP,
            ),
        )
    }
}
