package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.TurkeyCitiesData
import com.example.model.DistrictOption
import com.example.model.LocalityKind
import com.example.model.LocalityOption
import com.example.model.PlaceSearchResult
import com.example.model.TurkishCity
import com.example.ui.theme.LocalAnimationLevel
import com.example.ui.theme.TabularTimeStyle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class SheetStageKey(
    val depth: Int,
    val tag: String
)

/**
 * Silky 60 FPS GPU-animated Location Picker Modal matching OnboardingLocationStep 1-to-1.
 * Adapts seamlessly to Light (Gün Kağıt) and Dark (Gün Mürekkep) themes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CityPickerSheet(
    selectedCity: TurkishCity,
    pickerProvince: TurkishCity?,
    pickerDistrict: DistrictOption?,
    pickerDistricts: List<DistrictOption>,
    pickerLocalities: List<LocalityOption>,
    searchQuery: String,
    searchResults: List<PlaceSearchResult>,
    isSearchingPlaces: Boolean,
    isLoadingDistricts: Boolean,
    isLoadingLocalities: Boolean,
    isSavingLocation: Boolean,
    isDetectingLocation: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSelectProvince: (TurkishCity) -> Unit,
    onSelectDistrict: (DistrictOption) -> Unit,
    onConfirmLocality: (LocalityOption) -> Unit,
    onBackToProvinces: () -> Unit,
    onBackToDistricts: () -> Unit,
    onConfirmPlaceResult: (PlaceSearchResult) -> Unit,
    onRequestLocation: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val isSearching = searchQuery.trim().length >= 2

    val stageKey = remember(isSearching, pickerProvince?.id, pickerDistrict?.name) {
        when {
            isSearching -> SheetStageKey(3, "search")
            pickerDistrict != null -> SheetStageKey(2, "dist_${pickerDistrict.name}")
            pickerProvince != null -> SheetStageKey(1, "prov_${pickerProvince.id}")
            else -> SheetStageKey(0, "provinces")
        }
    }

    val headerTitle = when {
        isSearching -> "Arama"
        pickerDistrict != null -> pickerDistrict.name
        pickerProvince != null -> pickerProvince.province
        else -> "Konum"
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (!isSavingLocation) {
                onBackToProvinces()
                onDismiss()
            }
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            if (isSavingLocation) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(30.dp),
                        strokeWidth = 2.6.dp,
                        color = green
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Vakitler hazırlanıyor",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                // 1. Animated Minimal Header + Tactile GPS Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AnimatedContent(
                        targetState = headerTitle,
                        transitionSpec = {
                            if (!animLevel.allowsMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else if (!animLevel.allowsRichMotion) {
                                fadeIn(tween(110)) togetherWith fadeOut(tween(80))
                            } else {
                                (slideInVertically(tween(240, easing = VakitMotionEase)) { it / 2 } +
                                    fadeIn(tween(220))) togetherWith
                                    (slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(160)))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        label = "sheet_location_title"
                    ) { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.2).sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    VakitTactilePill(
                        onClick = onRequestLocation,
                        enabled = !isDetectingLocation,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                        testTag = "gps_detect_button"
                    ) {
                        if (isDetectingLocation) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = green
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_vakit_gps),
                                contentDescription = stringResource(R.string.find_location_cd),
                                tint = green,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Konumum",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 2. Clean Pill Search Bar with Custom SVG Icons
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "İl, ilçe veya köy ara",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_search),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_clear),
                                    contentDescription = stringResource(R.string.close_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = green.copy(alpha = 0.65f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f),
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        cursorColor = green
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("city_search_input")
                )

                // 3. Smooth Animated Breadcrumb Back Chips
                AnimatedVisibility(
                    visible = !isSearching && (pickerProvince != null || pickerDistrict != null),
                    enter = if (animLevel.allowsMotion) {
                        expandVertically(tween(animLevel.duration(240, 120), easing = VakitMotionEase)) + fadeIn(tween(animLevel.duration(200, 100)))
                    } else EnterTransition.None,
                    exit = if (animLevel.allowsMotion) {
                        shrinkVertically(tween(animLevel.duration(180, 100))) + fadeOut(tween(animLevel.duration(140, 80)))
                    } else ExitTransition.None
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (pickerProvince != null) {
                            VakitTactilePill(
                                onClick = onBackToProvinces,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                testTag = "sheet_back_button"
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_arrow_back),
                                    contentDescription = "İllere dön",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "İller",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (pickerDistrict != null) {
                            VakitTactilePill(
                                onClick = onBackToDistricts,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                testTag = "sheet_back_districts_chip"
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_arrow_back),
                                    contentDescription = "İlçelere dön",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = pickerProvince?.province ?: "İlçeler",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 4. Silky 60 FPS GPU-Accelerated Drilldown Transitions
                AnimatedContent(
                    targetState = stageKey,
                    transitionSpec = {
                        if (!animLevel.allowsMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else if (!animLevel.allowsRichMotion || targetState.depth == 3 || initialState.depth == 3) {
                            fadeIn(tween(animLevel.duration(200, 110))) togetherWith fadeOut(tween(animLevel.duration(150, 80)))
                        } else {
                            val forward = targetState.depth >= initialState.depth
                            val enterSlide = slideInHorizontally(
                                animationSpec = tween(300, easing = VakitMotionEase)
                            ) { w -> if (forward) (w * 0.28f).toInt() else -(w * 0.28f).toInt() }
                            val exitSlide = slideOutHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing)
                            ) { w -> if (forward) -(w * 0.20f).toInt() else (w * 0.20f).toInt() }
                            (enterSlide + scaleIn(
                                initialScale = 0.97f,
                                animationSpec = tween(300, easing = VakitMotionEase)
                            ) + fadeIn(tween(260))) togetherWith (exitSlide + fadeOut(tween(170)))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 320.dp, max = 460.dp),
                    label = "sheet_location_drilldown"
                ) { stage ->
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (stage.depth == 2) Modifier.testTag("sheet_localities_list") else Modifier
                            ),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (stage.depth) {
                            3 -> {
                                if (isSearchingPlaces && searchResults.isEmpty()) {
                                    item(key = "sheet_searching_loader") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 36.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.2.dp,
                                                color = green
                                            )
                                        }
                                    }
                                } else if (searchResults.isEmpty()) {
                                    item(key = "sheet_no_results") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 36.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Sonuç bulunamadı",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else {
                                    itemsIndexed(
                                        items = searchResults,
                                        key = { _, place -> place.id }
                                    ) { index, place ->
                                        AnimatedSheetLocationRow(
                                            index = index,
                                            badgeText = null,
                                            iconRes = if (place.localityName != null) {
                                                R.drawable.ic_vakit_village
                                            } else {
                                                R.drawable.ic_vakit_pin
                                            },
                                            title = place.title,
                                            caption = place.subtitle,
                                            trailingTag = place.badgeLabel,
                                            isSelected = false,
                                            showChevron = false,
                                            onClick = { onConfirmPlaceResult(place) },
                                            testTag = "sheet_place_${place.id}",
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }
                            }

                            2 -> {
                                if (isLoadingLocalities && pickerLocalities.size <= 1) {
                                    item(key = "sheet_loc_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 14.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.dp,
                                                color = green
                                            )
                                        }
                                    }
                                }
                                itemsIndexed(
                                    items = pickerLocalities,
                                    key = { _, loc -> loc.id }
                                ) { index, loc ->
                                    val isCenter = loc.kind == LocalityKind.CENTER
                                    val isCurrentLoc = if (isCenter) {
                                        selectedCity.locality == null &&
                                            selectedCity.diyanetIlceId != null &&
                                            selectedCity.diyanetIlceId == pickerDistrict?.ilceId
                                    } else {
                                        selectedCity.locality.equals(loc.name, ignoreCase = true)
                                    }
                                    AnimatedSheetLocationRow(
                                        index = index,
                                        badgeText = null,
                                        iconRes = if (isCenter) R.drawable.ic_vakit_district else R.drawable.ic_vakit_village,
                                        title = loc.name,
                                        caption = null,
                                        trailingTag = if (isCenter) "Merkez" else loc.kind.badgeLabel,
                                        isSelected = isCurrentLoc,
                                        showChevron = false,
                                        onClick = { onConfirmLocality(loc) },
                                        testTag = if (isCenter) {
                                            "sheet_district_center_${pickerDistrict?.name}"
                                        } else {
                                            "sheet_locality_${loc.id}"
                                        },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }

                            1 -> {
                                if (isLoadingDistricts) {
                                    item(key = "sheet_dist_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 36.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.2.dp,
                                                color = green
                                            )
                                        }
                                    }
                                } else {
                                    itemsIndexed(
                                        items = pickerDistricts,
                                        key = { _, d -> "${d.ilceId ?: d.name}_${d.province.id}" }
                                    ) { index, district ->
                                        val isCurrent = !district.ilceId.isNullOrBlank() &&
                                            district.ilceId == selectedCity.diyanetIlceId
                                        AnimatedSheetLocationRow(
                                            index = index,
                                            badgeText = null,
                                            iconRes = R.drawable.ic_vakit_district,
                                            title = district.name,
                                            caption = null,
                                            trailingTag = null,
                                            isSelected = isCurrent,
                                            showChevron = true,
                                            onClick = { onSelectDistrict(district) },
                                            testTag = "district_item_${district.name}",
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }
                            }

                            else -> {
                                itemsIndexed(
                                    items = TurkeyCitiesData.provinces81,
                                    key = { _, province -> province.id }
                                ) { index, province ->
                                    val isCurrent = province.plateCode == selectedCity.plateCode
                                    AnimatedSheetLocationRow(
                                        index = index,
                                        badgeText = String.format(java.util.Locale.US, "%02d", province.plateCode),
                                        iconRes = null,
                                        title = province.province,
                                        caption = null,
                                        trailingTag = null,
                                        isSelected = isCurrent,
                                        showChevron = true,
                                        onClick = { onSelectProvince(province) },
                                        testTag = "city_item_${province.id}",
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedSheetLocationRow(
    index: Int,
    badgeText: String?,
    @DrawableRes iconRes: Int?,
    title: String,
    caption: String?,
    trailingTag: String?,
    isSelected: Boolean,
    showChevron: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && animLevel.allowsRichMotion) 0.975f else 1f,
        animationSpec = if (animLevel.allowsRichMotion) {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            )
        } else {
            snap()
        },
        label = "sheet_row_press"
    )

    val shouldStagger = animLevel.allowsRichMotion && index < 10
    val enterAlpha = remember { Animatable(if (shouldStagger) 0f else 1f) }
    val enterOffsetY = remember { Animatable(if (shouldStagger) 16f else 0f) }

    LaunchedEffect(shouldStagger) {
        if (!shouldStagger) {
            enterAlpha.snapTo(1f)
            enterOffsetY.snapTo(0f)
            return@LaunchedEffect
        }
        delay(index * 16L)
        coroutineScope {
            launch { enterAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
            launch { enterOffsetY.animateTo(0f, tween(260, easing = VakitMotionEase)) }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) green.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (isSelected) 1.2.dp else 0.9.dp,
            color = if (isSelected) green.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
                alpha = enterAlpha.value
                translationY = enterOffsetY.value
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        if (isSelected) green.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (badgeText != null) {
                    Text(
                        text = badgeText,
                        style = TabularTimeStyle.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (isSelected) green else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                } else if (iconRes != null) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = if (isSelected) green else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!caption.isNullOrBlank()) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isSelected) {
                Spacer(modifier = Modifier.width(8.dp))
                VakitGreenCheckCircle(visible = true, size = 20.dp)
            } else if (!trailingTag.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = trailingTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (showChevron) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_chevron_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
