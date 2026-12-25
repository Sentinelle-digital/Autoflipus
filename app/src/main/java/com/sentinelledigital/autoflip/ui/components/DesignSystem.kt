package com.sentinelledigital.autoflip.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sentinelledigital.autoflip.i18n.tr
import com.sentinelledigital.autoflip.ui.i18n.Text
import com.sentinelledigital.autoflip.ui.theme.AutoFlipRadius
import com.sentinelledigital.autoflip.ui.theme.AutoFlipSize
import com.sentinelledigital.autoflip.ui.theme.Background
import com.sentinelledigital.autoflip.ui.theme.Border
import com.sentinelledigital.autoflip.ui.theme.InterFontFamily
import com.sentinelledigital.autoflip.ui.theme.Primary
import com.sentinelledigital.autoflip.ui.theme.PrimaryMuted
import com.sentinelledigital.autoflip.ui.theme.Surface
import com.sentinelledigital.autoflip.ui.theme.SurfaceElevated
import com.sentinelledigital.autoflip.ui.theme.TextPrimary
import com.sentinelledigital.autoflip.ui.theme.TextSecondary
import com.sentinelledigital.autoflip.ui.theme.TextTertiary

/** Smart search bar: 48dp tall, surface background, 12dp radius, single green focus ring. */
@Composable
fun AutoFlipSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(AutoFlipRadius.search)
    // Text set from outside (a tapped suggestion) puts the cursor at the end.
    var fieldValue by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (fieldValue.text != value) fieldValue = TextFieldValue(value, TextRange(value.length))
    BasicTextField(
        value = fieldValue,
        onValueChange = {
            fieldValue = it
            if (it.text != value) onValueChange(it.text)
        },
        singleLine = true,
        textStyle = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            color = TextPrimary
        ),
        cursorBrush = SolidColor(Primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = modifier
            .height(AutoFlipSize.searchBarHeight)
            .onFocusChanged { focused = it.isFocused }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(Surface)
                    .border(1.dp, if (focused) Primary.copy(alpha = 0.7f) else Border, shape)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = if (focused) Primary else TextTertiary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    innerTextField()
                }
            }
        }
    )
}

/** Primary action: 48dp tall (40dp when [height] is set), 12dp radius, vivid green, dark label. */
@Composable
fun AutoFlipPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    height: Dp = AutoFlipSize.buttonHeight,
    testTag: String? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(AutoFlipRadius.button),
        colors = ButtonDefaults.buttonColors(
            containerColor = Primary,
            contentColor = Background,
            disabledContainerColor = SurfaceElevated,
            disabledContentColor = TextTertiary
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = modifier
            .height(height)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Filter chip: 36dp tall, 20dp radius. Selected = soft green pill, unselected = dark surface pill. */
@Composable
fun AutoFlipFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    testTag: String? = null
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(AutoFlipRadius.chip),
        color = if (selected) PrimaryMuted else Surface,
        contentColor = if (selected) Primary else TextSecondary,
        border = BorderStroke(1.dp, if (selected) Primary.copy(alpha = 0.45f) else Border),
        modifier = modifier
            .height(AutoFlipSize.filterChipHeight)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) Primary else TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) Color.Unspecified else TextTertiary,
                maxLines = 1
            )
        }
    }
}

/** Secondary icon action: 36dp rounded square on elevated surface. */
@Composable
fun AutoFlipIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TextPrimary,
    size: Dp = 36.dp
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = SurfaceElevated,
        border = BorderStroke(1.dp, Border),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = tr(description), tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

/** Elegant skeleton card shown while live results load. */
@Composable
fun VehicleCardSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    val shape = RoundedCornerShape(AutoFlipRadius.card)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface)
            .border(1.dp, Border, shape)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(AutoFlipSize.vehicleImageHeight)
                .background(SurfaceElevated.copy(alpha = alpha))
        )
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SkeletonBar(width = 132.dp, height = 24.dp, alpha = alpha)
            SkeletonBar(width = 220.dp, height = 16.dp, alpha = alpha)
            SkeletonBar(width = 240.dp, height = 12.dp, alpha = alpha)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonBar(width = 84.dp, height = 28.dp, alpha = alpha, radius = 14.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkeletonBar(width = 78.dp, height = 36.dp, alpha = alpha, radius = 12.dp)
                    SkeletonBar(width = 36.dp, height = 36.dp, alpha = alpha, radius = 10.dp)
                    SkeletonBar(width = 36.dp, height = 36.dp, alpha = alpha, radius = 10.dp)
                }
            }
        }
    }
}

@Composable
private fun SkeletonBar(width: Dp, height: Dp, alpha: Float, radius: Dp = 6.dp) {
    Box(
        Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(radius))
            .background(SurfaceElevated.copy(alpha = alpha))
    )
}

/** Shared colors for outlined text fields (search filters, forms). */
@Composable
fun autoFlipFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedContainerColor = Surface,
    unfocusedContainerColor = Surface,
    cursorColor = Primary,
    focusedBorderColor = Primary.copy(alpha = 0.7f),
    unfocusedBorderColor = Border,
    focusedLabelColor = Primary,
    unfocusedLabelColor = TextSecondary,
    focusedPlaceholderColor = TextTertiary,
    unfocusedPlaceholderColor = TextTertiary,
    disabledBorderColor = Border,
    disabledTextColor = TextTertiary
)

/** Country flag emoji for source badges and source rows. */
fun countryFlag(code: String): String = when (code.trim().uppercase()) {
    "BE" -> "🇧🇪"
    "NL" -> "🇳🇱"
    "LU" -> "🇱🇺"
    "FR" -> "🇫🇷"
    "DE" -> "🇩🇪"
    "ES" -> "🇪🇸"
    "IT" -> "🇮🇹"
    "AT" -> "🇦🇹"
    "PT" -> "🇵🇹"
    "EU" -> "🇪🇺"
    else -> "🌍"
}

/** Human country label used by the sources panel. */
fun countryName(code: String): String = when (code.trim().uppercase()) {
    "BE" -> "Belgique"
    "NL" -> "Pays-Bas"
    "LU" -> "Luxembourg"
    "FR" -> "France"
    "DE" -> "Allemagne"
    "ES" -> "Espagne"
    "IT" -> "Italie"
    "AT" -> "Autriche"
    "PT" -> "Portugal"
    else -> "International"
}
