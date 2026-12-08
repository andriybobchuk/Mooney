package com.andriybobchuk.mooney.mooney.presentation.assets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import com.andriybobchuk.mooney.mooney.domain.LicensePlate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import mooney.composeapp.generated.resources.Res
import mooney.composeapp.generated.resources.din1451_mittelschrift
import org.jetbrains.compose.resources.Font

/**
 * Countries the plate picker offers, in display order. Any ISO code outside
 * this list still renders (generic EU-band style), so a backup from a future
 * version with more countries never breaks the UI.
 */
internal val SUPPORTED_PLATE_COUNTRIES = listOf(
    "PL", "UA", "DE", "GB", "US", "CZ", "SK", "LT", "FR", "IT", "ES",
    "NL", "AT", "CH", "SE", "NO", "DK", "CA", "AU"
)

/** What sits above the country code in the blue band. */
private sealed interface PlateEmblem {
    data object EuStars : PlateEmblem

    /** Horizontal stripes, top to bottom. */
    data class Flag(val stripes: List<Color>) : PlateEmblem
}

/** Visual recipe for one country's plate. Everything scales off the height. */
private data class PlateStyle(
    val bandCode: String,
    val background: Color,
    val text: Color,
    val outline: Color,
    val band: Color?,
    val emblem: PlateEmblem?,
    val aspectRatio: Float
)

private val EU_BLUE = Color(0xFF0B3C9E)
private val EU_YELLOW = Color(0xFFFFCC00)
private val PLATE_WHITE = Color(0xFFF7F7F4)
private val PLATE_BLACK = Color(0xFF151515)
private val PLATE_OUTLINE = Color(0xFF2B2B2B)
private const val EU_RATIO = 520f / 114f
private const val US_RATIO = 2f
private const val AU_RATIO = 372f / 134f

private fun euPlate(
    bandCode: String,
    emblem: PlateEmblem,
    background: Color = PLATE_WHITE,
    text: Color = PLATE_BLACK
) = PlateStyle(
    bandCode = bandCode,
    background = background,
    text = text,
    outline = PLATE_OUTLINE,
    band = EU_BLUE,
    emblem = emblem,
    aspectRatio = EU_RATIO
)

private fun plainPlate(text: Color, background: Color = PLATE_WHITE, ratio: Float = US_RATIO) = PlateStyle(
    bandCode = "",
    background = background,
    text = text,
    outline = text,
    band = null,
    emblem = null,
    aspectRatio = ratio
)

@Suppress("CyclomaticComplexMethod")
private fun plateStyle(countryCode: String): PlateStyle = when (countryCode) {
    "PL" -> euPlate("PL", PlateEmblem.EuStars)
    "UA" -> euPlate("UA", PlateEmblem.Flag(listOf(Color(0xFF0057B7), Color(0xFFFFD700))))
    "NO" -> euPlate("N", PlateEmblem.Flag(listOf(Color(0xFFBA0C2F), Color.White, Color(0xFF00205B))))
    "DE" -> euPlate("D", PlateEmblem.EuStars)
    "FR" -> euPlate("F", PlateEmblem.EuStars)
    "IT" -> euPlate("I", PlateEmblem.EuStars)
    "ES" -> euPlate("E", PlateEmblem.EuStars)
    "AT" -> euPlate("A", PlateEmblem.EuStars)
    "SE" -> euPlate("S", PlateEmblem.EuStars)
    "NL" -> euPlate("NL", PlateEmblem.EuStars, background = Color(0xFFF9C80E))
    "GB" -> euPlate("UK", PlateEmblem.EuStars, background = Color(0xFFFFD500))
        .copy(band = Color(0xFF1B5E20), emblem = null)
    "CH" -> plainPlate(text = PLATE_BLACK, ratio = EU_RATIO)
    "US" -> plainPlate(text = Color(0xFF1C2E6B))
    "CA" -> plainPlate(text = Color(0xFF1D4F91))
    "AU" -> plainPlate(text = Color(0xFF0A5C36), ratio = AU_RATIO)
    else -> euPlate(countryCode, PlateEmblem.EuStars)
}

/**
 * A locally-drawn registration plate. Size it by height (the width follows
 * the country's real aspect ratio); works from a 16dp list badge up to a
 * full-width hero. Nothing here touches the network — the plate is pure
 * Compose drawing over the user's own text.
 */
@Composable
fun LicensePlateView(
    plate: LicensePlate,
    modifier: Modifier = Modifier
) {
    val style = remember(plate.countryCode) { plateStyle(plate.countryCode) }
    val density = LocalDensity.current
    // DIN 1451 Mittelschrift (OFL) — the typeface Polish, German and most
    // EU plates are cut from. Bundled so the plate looks right offline on
    // both platforms.
    val plateFont = FontFamily(Font(Res.font.din1451_mittelschrift, FontWeight.Normal))
    BoxWithConstraints(modifier = modifier.aspectRatio(style.aspectRatio)) {
        val h = maxHeight
        val w = maxWidth
        val corner = h * 0.09f
        val borderWidth = (h * 0.035f).coerceAtLeast(0.6.dp)
        val bandWidth = if (style.band != null) w * 0.085f else 0.dp
        val horizontalPad = h * 0.12f
        val available = w - bandWidth - horizontalPad * 2
        // Fill ~60% of the height, but shrink so long plates still fit.
        val charCount = plate.text.length.coerceAtLeast(1)
        val fontDp = minOf(h * 0.66f, available / (charCount * 0.6f))
        val fontSp = with(density) { fontDp.toSp() }
        val showBandDetail = h >= 22.dp

        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(corner))
                .background(style.background)
                .border(borderWidth, style.outline, RoundedCornerShape(corner))
        ) {
            if (style.band != null) {
                Column(
                    modifier = Modifier
                        .width(bandWidth)
                        .fillMaxHeight()
                        .background(style.band),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (showBandDetail) {
                        when (val emblem = style.emblem) {
                            is PlateEmblem.EuStars -> EuStarsRing(size = bandWidth * 0.68f)
                            is PlateEmblem.Flag -> FlagStripes(
                                width = bandWidth * 0.64f,
                                height = bandWidth * 0.42f,
                                stripes = emblem.stripes
                            )
                            null -> Unit
                        }
                        if (style.emblem != null) Spacer(Modifier.height(h * 0.06f))
                        Text(
                            text = style.bandCode,
                            color = Color.White,
                            fontSize = with(density) { (h * 0.2f).toSp() },
                            lineHeight = with(density) { (h * 0.22f).toSp() },
                            fontFamily = plateFont,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = horizontalPad),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = plate.text,
                    color = style.text,
                    fontSize = fontSp,
                    lineHeight = fontSp,
                    fontFamily = plateFont,
                    letterSpacing = fontSp * 0.04f,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}

/** The 12-star EU ring, drawn as dots — at plate-band sizes stars read as dots anyway. */
@Composable
private fun EuStarsRing(size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val ringRadius = this.size.minDimension * 0.4f
        val dotRadius = this.size.minDimension / 13f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        repeat(12) { i ->
            val angle = (i / 12.0) * 2 * PI
            drawCircle(
                color = EU_YELLOW,
                radius = dotRadius,
                center = Offset(
                    x = center.x + (ringRadius * cos(angle)).toFloat(),
                    y = center.y + (ringRadius * sin(angle)).toFloat()
                )
            )
        }
    }
}

@Composable
private fun FlagStripes(width: Dp, height: Dp, stripes: List<Color>) {
    Column(
        modifier = Modifier
            .width(width)
            .height(height)
            .border(0.5.dp, Color.White.copy(alpha = 0.6f))
    ) {
        stripes.forEach { color ->
            Box(Modifier.fillMaxWidth().weight(1f).background(color))
        }
    }
}

/**
 * Country selector for the "Add license plate" form: a selector row in the
 * same style as the Category / Currency rows that opens a dropdown of ISO
 * codes. Codes only — no names, no flags — so it reads like the band on
 * the plate itself.
 */
@Composable
fun PlateCountryDropdown(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { expanded = true }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selected,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = androidx.compose.material.icons.Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            SUPPORTED_PLATE_COUNTRIES.forEach { code ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = code,
                            fontWeight = if (code == selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        onSelect(code)
                        expanded = false
                    }
                )
            }
        }
    }
}
