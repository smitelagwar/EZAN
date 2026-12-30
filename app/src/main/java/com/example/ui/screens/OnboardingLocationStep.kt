package com.example.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.ui.VakitUiState
import com.example.ui.components.VakitBrandColors
import com.example.ui.theme.TabularTimeStyle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val LocationMotionEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private data class LocationStageKey(
    val depth: Int,
    val tag: String
)

/**
 * Step 2: Ultra-clean, zero-clutter, 60 FPS GPU-animated Location Picker
 * (81 İl -> İlçe -> Köy / Belde + instant search & GPS).
 */
@Composable
internal fun LocationStepContent(
    state: VakitUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectProvince: (TurkishCity) -> Unit,
    onSelectDistrict: (DistrictOption) -> Unit,
    onConfirmLocality: (LocalityOption) -> Unit,
    onConfirmPlaceResult: (PlaceSearchResult) -> Unit,
    onBackToProvinces: () -> Unit,
    onBackToDistricts: () -> Unit,
    onResetSelectedLocation: () -> Unit,
    onRequestGpsHelp: () -> Unit,
    onContinue: () -> Unit
) {
    AnimatedContent(
        targetState = state.onboardingLocationConfirmed,
        transitionSpec = {
            if (targetState) {
                (scaleIn(
                    initialScale = 0.94f,
                    animationSpec = tween(340, easing = LocationMotionEase)
                ) + fadeIn(tween(280))) togetherWith (scaleOut(
                    targetScale = 0.96f,
                    animationSpec = tween(220, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(180)))
            } else {
                (scaleIn(
                    initialScale = 0.96f,
                    animationSpec = tween(300, easing = LocationMotionEase)
                ) + fadeIn(tween(240))) togetherWith (scaleOut(
                    targetScale = 0.95f,
                    animationSpec = tween(200, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(180)))
            }
        },
        modifier = Modifier.fillMaxSize(),
        label = "oobe_location_confirmed_switch"
    ) { isConfirmed ->
        if (isConfirmed) {
            ConfirmedLocationView(
                state = state,
                onChangeLocation = onResetSelectedLocation,
                onContinue = onContinue
            )
        } else {
            BrowseLocationView(
                state = state,
                onSearchQueryChange = onSearchQueryChange,
                onSelectProvince = onSelectProvince,
                onSelectDistrict = onSelectDistrict,
                onConfirmLocality = onConfirmLocality,
                onConfirmPlaceResult = onConfirmPlaceResult,
                onBackToProvinces = onBackToProvinces,
                onBackToDistricts = onBackToDistricts,
                onRequestGpsHelp = onRequestGpsHelp
            )
        }
    }
}

@Composable
private fun ConfirmedLocationView(
    state: VakitUiState,
    onChangeLocation: () -> Unit,
    onContinue: () -> Unit
) {
    val badgeScale = remember { Animatable(0.84f) }
    LaunchedEffect(Unit) {
        badgeScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(0.7f))

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = VakitBrandColors.ObsidianCard,
            border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder.copy(alpha = 0.85f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("oobe_location_confirmed_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .graphicsLayer {
                            scaleX = badgeScale.value
                            scaleY = badgeScale.value
                        }
                        .background(
                            VakitBrandColors.EmeraldStart.copy(alpha = 0.14f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_vakit_pin),
                        contentDescription = null,
                        tint = VakitBrandColors.EmeraldEnd,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = state.selectedCity.displayName,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = VakitBrandColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (state.selectedCity.fullRegionCaption != state.selectedCity.displayName) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = state.selectedCity.fullRegionCaption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = VakitBrandColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = CircleShape,
                    color = VakitBrandColors.ObsidianSurface
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.isOnboardingBackgroundSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.8.dp,
                                color = VakitBrandColors.EmeraldEnd
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Güncelleniyor",
                                style = MaterialTheme.typography.labelMedium,
                                color = VakitBrandColors.TextSecondary
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_vakit_check),
                                contentDescription = null,
                                tint = VakitBrandColors.EmeraldStart,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Hazır",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = VakitBrandColors.EmeraldEnd
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                OutlinedButton(
                    onClick = onChangeLocation,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("oobe_change_location_btn")
                ) {
                    Text(
                        text = "Değiştir",
                        style = MaterialTheme.typography.labelLarge,
                        color = VakitBrandColors.TextPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        OnboardingPrimaryButton(
            label = stringResource(R.string.oobe_continue_button),
            accentColor = VakitBrandColors.GunPaper,
            onClick = onContinue,
            testTag = "oobe_location_next_btn"
        )
    }
}

@Composable
private fun BrowseLocationView(
    state: VakitUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectProvince: (TurkishCity) -> Unit,
    onSelectDistrict: (DistrictOption) -> Unit,
    onConfirmLocality: (LocalityOption) -> Unit,
    onConfirmPlaceResult: (PlaceSearchResult) -> Unit,
    onBackToProvinces: () -> Unit,
    onBackToDistricts: () -> Unit,
    onRequestGpsHelp: () -> Unit
) {
    val isSearching = state.placeSearchQuery.trim().length >= 2

    val stageKey = remember(isSearching, state.pickerProvince?.id, state.pickerDistrict?.name) {
        when {
            isSearching -> LocationStageKey(3, "search")
            state.pickerDistrict != null -> LocationStageKey(2, "dist_${state.pickerDistrict.name}")
            state.pickerProvince != null -> LocationStageKey(1, "prov_${state.pickerProvince.id}")
            else -> LocationStageKey(0, "provinces")
        }
    }

    val headerTitle = when {
        isSearching -> "Arama"
        state.pickerDistrict != null -> state.pickerDistrict.name
        state.pickerProvince != null -> state.pickerProvince.province
        else -> "Konum"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 14.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // Animated Minimal Header + Compact GPS Button (zero filler sentences)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AnimatedContent(
                targetState = headerTitle,
                transitionSpec = {
                    (slideInVertically(tween(240, easing = LocationMotionEase)) { it / 2 } +
                        fadeIn(tween(220))) togetherWith
                        (slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(160)))
                },
                modifier = Modifier.weight(1f),
                label = "oobe_location_title"
            ) { title ->
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    ),
                    color = VakitBrandColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            TactilePillButton(
                onClick = onRequestGpsHelp,
                enabled = !state.isDetectingLocation,
                containerColor = VakitBrandColors.ObsidianCard,
                borderColor = VakitBrandColors.ObsidianBorder,
                testTag = "oobe_gps_btn"
            ) {
                if (state.isDetectingLocation) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = VakitBrandColors.EmeraldEnd
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_vakit_gps),
                        contentDescription = null,
                        tint = VakitBrandColors.EmeraldEnd,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Konumum",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = VakitBrandColors.TextPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Clean Pill Search Field with Custom SVG Icon
        OutlinedTextField(
            value = state.placeSearchQuery,
            onValueChange = onSearchQueryChange,
            singleLine = true,
            placeholder = {
                Text(
                    text = "İl, ilçe veya köy ara",
                    color = VakitBrandColors.TextSecondary
                )
            },
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_search),
                    contentDescription = null,
                    tint = VakitBrandColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (state.placeSearchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_clear),
                            contentDescription = "Temizle",
                            tint = VakitBrandColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            },
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = VakitBrandColors.ObsidianCard,
                unfocusedContainerColor = VakitBrandColors.ObsidianCard,
                focusedBorderColor = VakitBrandColors.GunPaper.copy(alpha = 0.45f),
                unfocusedBorderColor = VakitBrandColors.ObsidianBorder.copy(alpha = 0.65f),
                focusedTextColor = VakitBrandColors.TextPrimary,
                unfocusedTextColor = VakitBrandColors.TextPrimary,
                cursorColor = VakitBrandColors.GunPaper
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("oobe_location_search")
        )

        // Smooth Animated Breadcrumbs (visible only when drilled into province or district)
        AnimatedVisibility(
            visible = !isSearching && (state.pickerProvince != null || state.pickerDistrict != null),
            enter = expandVertically(tween(240, easing = LocationMotionEase)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.pickerProvince != null) {
                    TactilePillButton(
                        onClick = onBackToProvinces,
                        containerColor = VakitBrandColors.ObsidianSurface,
                        borderColor = VakitBrandColors.ObsidianBorder.copy(alpha = 0.7f),
                        testTag = "oobe_back_provinces_chip"
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_arrow_back),
                            contentDescription = null,
                            tint = VakitBrandColors.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "İller",
                            style = MaterialTheme.typography.labelMedium,
                            color = VakitBrandColors.TextPrimary
                        )
                    }
                }
                if (state.pickerDistrict != null) {
                    TactilePillButton(
                        onClick = onBackToDistricts,
                        containerColor = VakitBrandColors.ObsidianSurface,
                        borderColor = VakitBrandColors.ObsidianBorder.copy(alpha = 0.7f),
                        testTag = "oobe_back_districts_chip"
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_vakit_arrow_back),
                            contentDescription = null,
                            tint = VakitBrandColors.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = state.pickerProvince?.province ?: "İlçeler",
                            style = MaterialTheme.typography.labelMedium,
                            color = VakitBrandColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Silky 60 FPS GPU-Accelerated Drilldown Transitions (İl <-> İlçe <-> Köy/Belde <-> Arama)
        AnimatedContent(
            targetState = stageKey,
            transitionSpec = {
                if (targetState.depth == 3 || initialState.depth == 3) {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                } else {
                    val forward = targetState.depth >= initialState.depth
                    val enterSlide = slideInHorizontally(
                        animationSpec = tween(300, easing = LocationMotionEase)
                    ) { w -> if (forward) (w * 0.28f).toInt() else -(w * 0.28f).toInt() }
                    val exitSlide = slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing)
                    ) { w -> if (forward) -(w * 0.20f).toInt() else (w * 0.20f).toInt() }
                    (enterSlide + scaleIn(
                        initialScale = 0.97f,
                        animationSpec = tween(300, easing = LocationMotionEase)
                    ) + fadeIn(tween(260))) togetherWith (exitSlide + fadeOut(tween(170)))
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            label = "oobe_location_drilldown"
        ) { stage ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (stage.depth) {
                    3 -> {
                        if (state.isSearchingPlaces && state.placeSearchResults.isEmpty()) {
                            item(key = "searching_loader") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 36.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        strokeWidth = 2.4.dp,
                                        color = VakitBrandColors.GunPaper
                                    )
                                }
                            }
                        } else if (state.placeSearchResults.isEmpty()) {
                            item(key = "no_results") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 36.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Sonuç bulunamadı",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = VakitBrandColors.TextSecondary
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = state.placeSearchResults,
                                key = { _, place -> place.id }
                            ) { index, place ->
                                MinimalLocationRow(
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
                                    showChevron = false,
                                    onClick = { onConfirmPlaceResult(place) },
                                    testTag = "oobe_place_${place.id}",
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }

                    2 -> {
                        if (state.isLoadingLocalities && state.pickerLocalities.size <= 1) {
                            item(key = "loc_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = VakitBrandColors.GunPaper
                                    )
                                }
                            }
                        }
                        itemsIndexed(
                            items = state.pickerLocalities,
                            key = { _, loc -> loc.id }
                        ) { index, loc ->
                            val isCenter = loc.kind == LocalityKind.CENTER
                            MinimalLocationRow(
                                index = index,
                                badgeText = null,
                                iconRes = if (isCenter) R.drawable.ic_vakit_district else R.drawable.ic_vakit_village,
                                title = loc.name,
                                caption = null,
                                trailingTag = if (isCenter) "Merkez" else loc.kind.badgeLabel,
                                showChevron = false,
                                onClick = { onConfirmLocality(loc) },
                                testTag = "oobe_locality_${loc.id}",
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    1 -> {
                        if (state.isLoadingDistricts) {
                            item(key = "dist_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 36.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        strokeWidth = 2.4.dp,
                                        color = VakitBrandColors.GunPaper
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = state.pickerDistricts,
                                key = { _, d -> "${d.name}_${d.ilceId}" }
                            ) { index, district ->
                                MinimalLocationRow(
                                    index = index,
                                    badgeText = null,
                                    iconRes = R.drawable.ic_vakit_district,
                                    title = district.name,
                                    caption = null,
                                    trailingTag = null,
                                    showChevron = true,
                                    onClick = { onSelectDistrict(district) },
                                    testTag = "oobe_district_${district.name}",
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
                            MinimalLocationRow(
                                index = index,
                                badgeText = String.format(java.util.Locale.US, "%02d", province.plateCode),
                                iconRes = null,
                                title = province.province,
                                caption = null,
                                trailingTag = null,
                                showChevron = true,
                                onClick = { onSelectProvince(province) },
                                testTag = "oobe_province_${province.id}",
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalLocationRow(
    index: Int,
    badgeText: String?,
    @DrawableRes iconRes: Int?,
    title: String,
    caption: String?,
    trailingTag: String?,
    showChevron: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "row_press_scale"
    )

    // Ultra-light GPU-only cascade entrance for initial visible items (zero layout thrash)
    val shouldStagger = index < 10
    val enterAlpha = remember { Animatable(if (shouldStagger) 0f else 1f) }
    val enterOffsetY = remember { Animatable(if (shouldStagger) 18f else 0f) }

    LaunchedEffect(Unit) {
        if (!shouldStagger) return@LaunchedEffect
        delay(index * 16L)
        coroutineScope {
            launch { enterAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
            launch { enterOffsetY.animateTo(0f, tween(260, easing = LocationMotionEase)) }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VakitBrandColors.ObsidianCard,
        border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder.copy(alpha = 0.55f)),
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
                indication = androidx.compose.material3.ripple(color = VakitBrandColors.GunPaper),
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
                    .size(38.dp)
                    .background(
                        VakitBrandColors.ObsidianSurface,
                        RoundedCornerShape(11.dp)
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
                        color = VakitBrandColors.GunPaper.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                } else if (iconRes != null) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = VakitBrandColors.GunPaper.copy(alpha = 0.85f),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(13.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = VakitBrandColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!caption.isNullOrBlank()) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = VakitBrandColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!trailingTag.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = VakitBrandColors.ObsidianSurface
                ) {
                    Text(
                        text = trailingTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = VakitBrandColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (showChevron) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_vakit_chevron_right),
                    contentDescription = null,
                    tint = VakitBrandColors.TextSecondary.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun TactilePillButton(
    onClick: () -> Unit,
    containerColor: Color,
    borderColor: Color,
    testTag: String,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pill_press_scale"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = VakitBrandColors.GunPaper),
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            content()
        }
    }
}
