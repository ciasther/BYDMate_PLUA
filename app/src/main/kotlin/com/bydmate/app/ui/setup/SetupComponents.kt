package com.bydmate.app.ui.setup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.CardBorder
import com.bydmate.app.ui.theme.CardSurfaceElevated
import com.bydmate.app.ui.theme.NavyDark
import com.bydmate.app.ui.theme.NavyMid
import com.bydmate.app.ui.theme.SocRed
import com.bydmate.app.ui.theme.SocYellow
import com.bydmate.app.ui.theme.TextMuted
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary

/** Below this window width the start and setup screens and the rule editor drop their second column. */
private const val NARROW_WINDOW_DP = 840

@Composable
internal fun isNarrowWindow(widthDp: Float = LocalConfiguration.current.screenWidthDp.toFloat()): Boolean =
    widthDp < NARROW_WINDOW_DP

/** Uppercase section caption matching the assistant setup mock. */
@Composable
fun SetupSectionCaption(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        color = TextMuted,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp,
        modifier = modifier,
    )
}

/** Pill badge attached to an option card (e.g. «без интернета» or «рекомендуем»). */
@Composable
fun SetupBadge(
    text: String,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (highlighted) AccentGreen.copy(alpha = 0.5f) else CardBorder
    val textColor = if (highlighted) AccentGreen else TextSecondary
    Text(
        text = text,
        color = textColor,
        fontSize = 16.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .border(1.dp, borderColor, RoundedCornerShape(99.dp))
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** Radio-style selectable card used across the setup wizard and assistant settings pages. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupOptionCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    warning: String? = null,
    badge: String? = null,
    badgeHighlighted: Boolean = false,
    enabled: Boolean = true,
    disabledReason: String? = null,
    centerVertically: Boolean = false,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val borderColor = if (selected) AccentGreen else CardBorder
    val bgColor = if (selected) AccentGreen.copy(alpha = 0.07f) else NavyMid
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = if (centerVertically) Alignment.CenterVertically else Alignment.Top,
        ) {
            SetupRadioDot(
                selected = selected,
                modifier = if (centerVertically) Modifier else Modifier.padding(top = 2.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                // The badge goes under a title that leaves it no room.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = title,
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    if (badge != null) {
                        SetupBadge(badge, badgeHighlighted, Modifier.align(Alignment.CenterVertically))
                    }
                }
                if (!enabled && disabledReason != null) {
                    Text(
                        text = disabledReason,
                        color = TextSecondary,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                    )
                } else {
                    if (description != null) {
                        Text(
                            text = description,
                            color = TextSecondary,
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                        )
                    }
                    if (warning != null) {
                        Text(
                            text = warning,
                            color = SocYellow,
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                        )
                    }
                }
                if (extraContent != null) {
                    extraContent()
                }
            }
            if (trailing != null) {
                trailing()
            }
        }
    }
}

@Composable
private fun SetupRadioDot(
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(22.dp)
            .border(
                width = if (selected) 7.dp else 2.dp,
                color = if (selected) AccentGreen else TextMuted,
                shape = CircleShape,
            ),
    )
}

enum class SetupBannerTone { Positive, Neutral, Warning, Error }

/** Compact status banner; in a narrow window [trailing] goes below the text. */
@Composable
fun SetupStatusBanner(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tone: SetupBannerTone = SetupBannerTone.Positive,
    trailing: (@Composable () -> Unit)? = null,
) {
    val trailingBelow = isNarrowWindow()
    val (border, bg, tint) = when (tone) {
        SetupBannerTone.Positive -> Triple(AccentGreen, AccentGreen.copy(alpha = 0.08f), AccentGreen)
        SetupBannerTone.Neutral -> Triple(CardBorder, NavyMid, TextSecondary)
        SetupBannerTone.Warning -> Triple(SocYellow.copy(alpha = 0.7f), SocYellow.copy(alpha = 0.08f), SocYellow)
        SetupBannerTone.Error -> Triple(SocRed.copy(alpha = 0.7f), SocRed.copy(alpha = 0.08f), SocRed)
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.5.dp, border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = TextSecondary,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                    )
                }
                if (trailing != null && trailingBelow) {
                    Box(modifier = Modifier.padding(top = 8.dp)) { trailing() }
                }
            }
            if (trailing != null && !trailingBelow) {
                trailing()
            }
        }
    }
}

@Composable
fun SetupPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = AccentGreen,
            contentColor = NavyDark,
            disabledContainerColor = AccentGreen.copy(alpha = 0.3f),
            disabledContentColor = NavyDark.copy(alpha = 0.6f),
        ),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
        modifier = modifier.heightIn(min = 64.dp),
    ) {
        Text(
            text = text,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SetupSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = CardSurfaceElevated,
            contentColor = TextPrimary,
            disabledContainerColor = CardSurfaceElevated.copy(alpha = 0.5f),
            disabledContentColor = TextMuted,
        ),
        border = BorderStroke(1.dp, CardBorder),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = modifier.heightIn(min = 64.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.padding(end = 8.dp).size(24.dp),
            )
        }
        Text(
            text = text,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SetupGhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CardBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = TextSecondary,
            disabledContentColor = TextMuted,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        modifier = modifier.heightIn(min = 64.dp),
    ) {
        Text(
            text = text,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Masks an API key keeping the first 8 and last 4 characters visible when long enough. */
internal fun maskApiKey(key: String): String {
    val trimmed = key.trim()
    return when {
        trimmed.length > 14 -> "${trimmed.take(8)}••••${trimmed.takeLast(4)}"
        trimmed.length > 6 -> "${trimmed.take(4)}••••"
        trimmed.isNotEmpty() -> "••••"
        else -> ""
    }
}
