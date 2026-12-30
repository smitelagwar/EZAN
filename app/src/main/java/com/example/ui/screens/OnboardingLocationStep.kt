package com.example.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.ui.components.InteractiveTurkeyMap
import com.example.ui.components.LocationCategoryVisual
import com.example.ui.components.VakitBrandColors
import com.example.ui.components.buildPickerMapTarget
import com.example.ui.components.locationCategoryVisual
import com.example.ui.theme.TabularTimeStyle
import java.util.Locale
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val LocationMotionEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private data class LocationStageKey(
    val depth: Int,
    val tag: String
)

/**
 * Step 2: Fixed-Split Live Interactive Turkey Map (top) + Fluid 60 FPS GPU-animated
 * Location Picker (bottom: 81 İl -> İlçe -> Mahalle / Belde / Köy -> Onay).
 * Both panes remain locked in position and size across every drilldown and confirmation step.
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
    val isSearching = !state.onboardingLocationConfirmed && state.placeSearchQuery.trim().length >= 2

    val headerTitle = when {
        state.onboardingLocationConfirmed -> "Seçilen Konum"
        isSearching -> "Arama"
        state.pickerDistrict != null -> {
            if (state.pickerDistrict.name.equals("Merkez", ignoreCase = true)) {
                "${state.pickerProvince?.province.orEmpty()} Merkez"
            } else {
                state.pickerDistrict.name
            }
        }
        state.pickerProvince != null -> state.pickerProvince.province
        else -> "Konum"
    }

    val mapTarget = remember(
        state.onboardingLocationConfirmed,
        state.selectedCity,
        state.pickerProvince,
        state.pickerDistrict,
        state.pickerMapLat,
        state.pickerMapLon,
        state.isResolvingMapCoords,
        state.placeSearchQuery,
        state.placeSearchResults
    ) {
        buildPickerMapTarget(
            isConfirmed = state.onboardingLocationConfirmed,
            selectedCity = state.selectedCity,
            pickerProvince = state.pickerProvince,
            pickerDistrict = state.pickerDistrict,
            pickerMapLat = state.pickerMapLat,
            pickerMapLon = state.pickerMapLon,
            isResolvingMapCoords = state.isResolvingMapCoords,
            searchQuery = state.placeSearchQuery,
            searchResults = state.placeSearchResults
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 14.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        // 1. FIXED-HEIGHT TOP HEADER (Never shifts the map below)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AnimatedContent(
                targetState = headerTitle,
                transitionSpec = {
                    (slideInVertically(tween(200, easing = LocationMotionEase)) { it / 2 } +
                        fadeIn(tween(180))) togetherWith
                        (slideOutVertically(tween(140)) { -it / 2 } + fadeOut(tween(120)))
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

            AnimatedContent(
                targetState = state.onboardingLocationConfirmed,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "oobe_location_header_action"
            ) { confirmed ->
                if (confirmed) {
                    Surface(
                        shape = CircleShape,
                        color = if (state.isOnboardingBackgroundSyncing) {
                            VakitBrandColors.ObsidianCard
                        } else {
                            VakitBrandColors.EmeraldStart.copy(alpha = 0.14f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (state.isOnboardingBackgroundSyncing) {
                                VakitBrandColors.ObsidianBorder.copy(alpha = 0.7f)
                            } else {
                                VakitBrandColors.EmeraldStart.copy(alpha = 0.4f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.isOnboardingBackgroundSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 1.8.dp,
                                    color = VakitBrandColors.EmeraldEnd
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Vakitler alınıyor",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = VakitBrandColors.TextSecondary
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_vakit_check),
                                    contentDescription = null,
                                    tint = VakitBrandColors.EmeraldStart,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Diyanet Hazır",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = VakitBrandColors.EmeraldEnd
                                )
                            }
                        }
                    }
                } else {
                    TactilePillButton(
                        onClick = onRequestGpsHelp,
                        enabled = !state.isDetectingLocation,
                        containerColor = VakitBrandColors.ObsidianCard,
                        borderColor = VakitBrandColors.EmeraldStart.copy(alpha = 0.35f),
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
                            text = if (state.isDetectingLocation) "Bulunuyor" else "Konumum",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = VakitBrandColors.TextPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 2. FIXED-POSITION, FIXED-HEIGHT LIVE INTERACTIVE TURKEY MAP
        // Stays permanently anchored at the top — never grows, shrinks, or unmounts!
        InteractiveTurkeyMap(
            target = mapTarget,
            isDarkMap = true,
            onTapProvince = { province ->
                if (!state.onboardingLocationConfirmed) {
                    onSelectProvince(province)
                }
            },
            onResetToTurkey = {
                if (state.onboardingLocationConfirmed) {
                    onResetSelectedLocation()
                } else {
                    onBackToProvinces()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(214.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 3. FIXED-POSITION BOTTOM PANE (Always occupies the exact remaining weight(1f))
        AnimatedContent(
            targetState = state.onboardingLocationConfirmed,
            transitionSpec = {
                if (targetState) {
                    (scaleIn(
                        initialScale = 0.96f,
                        animationSpec = tween(240, easing = LocationMotionEase)
                    ) + fadeIn(tween(200))) togetherWith (scaleOut(
                        targetScale = 0.98f,
                        animationSpec = tween(160, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(130)))
                } else {
                    (scaleIn(
                        initialScale = 0.98f,
                        animationSpec = tween(220, easing = LocationMotionEase)
                    ) + fadeIn(tween(190))) togetherWith (scaleOut(
                        targetScale = 0.96f,
                        animationSpec = tween(150, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(120)))
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            label = "oobe_location_bottom_pane"
        ) { isConfirmed ->
            if (isConfirmed) {
                ConfirmedLocationPane(
                    state = state,
                    onChangeLocation = onResetSelectedLocation,
                    onContinue = onContinue
                )
            } else {
                BrowseLocationPane(
                    state = state,
                    onSearchQueryChange = onSearchQueryChange,
                    onSelectProvince = onSelectProvince,
                    onSelectDistrict = onSelectDistrict,
                    onConfirmLocality = onConfirmLocality,
                    onConfirmPlaceResult = onConfirmPlaceResult,
                    onBackToProvinces = onBackToProvinces,
                    onBackToDistricts = onBackToDistricts
                )
            }
        }
    }
}

@Composable
private fun ConfirmedLocationPane(
    state: VakitUiState,
    onChangeLocation: () -> Unit,
    onContinue: () -> Unit
) {
    val city = state.selectedCity
    val regionTrail = remember(city.fullRegionCaption) {
        city.fullRegionCaption.replace(" / ", "  ›  ")
    }
    val coordLat = state.pickerMapLat?.takeIf { it.isFinite() } ?: city.latitude
    val coordLon = state.pickerMapLon?.takeIf { it.isFinite() } ?: city.longitude
    val coordLabel = remember(coordLat, coordLon) {
        String.format(Locale.US, "%.3f°K  ·  %.3f°D", coordLat, coordLon)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = VakitBrandColors.ObsidianCard,
                border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder.copy(alpha = 0.78f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("oobe_location_confirmed_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(
                                    VakitBrandColors.EmeraldStart.copy(alpha = 0.14f),
                                    RoundedCornerShape(13.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_vakit_pin),
                                contentDescription = null,
                                tint = VakitBrandColors.EmeraldEnd,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = city.displayName,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.3).sp
                                ),
                                color = VakitBrandColors.TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (city.fullRegionCaption != city.displayName) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = regionTrail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = VakitBrandColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = coordLabel,
                                style = TabularTimeStyle.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = VakitBrandColors.EmeraldEnd.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    val changeInteraction = remember { MutableInteractionSource() }
                    val changePressed by changeInteraction.collectIsPressedAsState()
                    val changeScale by animateFloatAsState(
                        targetValue = if (changePressed) 0.975f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessHigh
                        ),
                        label = "change_loc_scale"
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = VakitBrandColors.ObsidianSurface,
                        border = BorderStroke(1.dp, VakitBrandColors.ObsidianBorder.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .graphicsLayer {
                                scaleX = changeScale
                                scaleY = changeScale
                            }
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = changeInteraction,
                                indication = androidx.compose.material3.ripple(color = VakitBrandColors.GunPaper),
                                onClick = onChangeLocation
                            )
                            .testTag("oobe_change_location_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_vakit_search),
                                contentDescription = null,
                                tint = VakitBrandColors.TextSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Başka Konum Seç",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = VakitBrandColors.TextPrimary
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OnboardingPrimaryButton(
            label = stringResource(R.string.oobe_continue_button),
            accentColor = VakitBrandColors.GunPaper,
            onClick = onContinue,
            testTag = "oobe_location_next_btn"
        )
    }
}

@Composable
private fun BrowseLocationPane(
    state: VakitUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectProvince: (TurkishCity) -> Unit,
    onSelectDistrict: (DistrictOption) -> Unit,
    onConfirmLocality: (LocalityOption) -> Unit,
    onConfirmPlaceResult: (PlaceSearchResult) -> Unit,
    onBackToProvinces: () -> Unit,
    onBackToDistricts: () -> Unit
) {
    val isSearching = state.placeSearchQuery.trim().length >= 2

    // Category filter chip state for Level 3 (resets whenever district changes)
    var selectedLocalityFilter by remember(state.pickerDistrict?.name, state.pickerProvince?.plateCode) {
        mutableStateOf<LocalityKind?>(null)
    }

    val stageKey = remember(isSearching, state.pickerProvince?.id, state.pickerDistrict?.name) {
        when {
            isSearching -> LocationStageKey(3, "search")
            state.pickerDistrict != null -> LocationStageKey(2, "dist_${state.pickerDistrict.name}")
            state.pickerProvince != null -> LocationStageKey(1, "prov_${state.pickerProvince.id}")
            else -> LocationStageKey(0, "provinces")
        }
    }

    // Pre-compute counts for Level 3 quick filter/legend bar
    val neighborhoodCount = remember(state.pickerLocalities) {
        state.pickerLocalities.count { it.kind == LocalityKind.NEIGHBORHOOD }
    }
    val townCount = remember(state.pickerLocalities) {
        state.pickerLocalities.count { it.kind == LocalityKind.TOWN }
    }
    val villageCount = remember(state.pickerLocalities) {
        state.pickerLocalities.count { it.kind == LocalityKind.VILLAGE }
    }
    val showLocalityCategoryChips = !isSearching &&
        stageKey.depth == 2 &&
        (neighborhoodCount > 0 || townCount > 0 || villageCount > 0)

    Column(modifier = Modifier.fillMaxSize()) {

        // Clean Pill Search Field
        OutlinedTextField(
            value = state.placeSearchQuery,
            onValueChange = onSearchQueryChange,
            singleLine = true,
            placeholder = {
                Text(
                    text = "İl, ilçe, mahalle veya köy ara",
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
                focusedBorderColor = VakitBrandColors.EmeraldStart.copy(alpha = 0.55f),
                unfocusedBorderColor = VakitBrandColors.ObsidianBorder.copy(alpha = 0.65f),
                focusedTextColor = VakitBrandColors.TextPrimary,
                unfocusedTextColor = VakitBrandColors.TextPrimary,
                cursorColor = VakitBrandColors.EmeraldEnd
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("oobe_location_search")
        )

        // Smooth Animated Breadcrumbs
        AnimatedVisibility(
            visible = !isSearching && (state.pickerProvince != null || state.pickerDistrict != null),
            enter = expandVertically(tween(200, easing = LocationMotionEase)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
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

        // Color-Coded Category Legend & Quick Filter Chips (Mahalle = Mavi · Belde = Mor · Köy = Yeşil)
        AnimatedVisibility(
            visible = showLocalityCategoryChips,
            enter = expandVertically(tween(200, easing = LocationMotionEase)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(140)) + fadeOut(tween(110))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LocalityFilterChip(
                    label = "Tümü",
                    dotColor = null,
                    selected = selectedLocalityFilter == null,
                    onClick = { selectedLocalityFilter = null },
                    testTag = "oobe_filter_all"
                )
                if (neighborhoodCount > 0) {
                    val vis = locationCategoryVisual(kind = LocalityKind.NEIGHBORHOOD, isDark = true)
                    LocalityFilterChip(
                        label = "Mahalle ($neighborhoodCount)",
                        dotColor = vis.accent,
                        selected = selectedLocalityFilter == LocalityKind.NEIGHBORHOOD,
                        onClick = {
                            selectedLocalityFilter = if (selectedLocalityFilter == LocalityKind.NEIGHBORHOOD) {
                                null
                            } else {
                                LocalityKind.NEIGHBORHOOD
                            }
                        },
                        testTag = "oobe_filter_neighborhood"
                    )
                }
                if (townCount > 0) {
                    val vis = locationCategoryVisual(kind = LocalityKind.TOWN, isDark = true)
                    LocalityFilterChip(
                        label = "Belde ($townCount)",
                        dotColor = vis.accent,
                        selected = selectedLocalityFilter == LocalityKind.TOWN,
                        onClick = {
                            selectedLocalityFilter = if (selectedLocalityFilter == LocalityKind.TOWN) {
                                null
                            } else {
                                LocalityKind.TOWN
                            }
                        },
                        testTag = "oobe_filter_town"
                    )
                }
                if (villageCount > 0) {
                    val vis = locationCategoryVisual(kind = LocalityKind.VILLAGE, isDark = true)
                    LocalityFilterChip(
                        label = "Köy ($villageCount)",
                        dotColor = vis.accent,
                        selected = selectedLocalityFilter == LocalityKind.VILLAGE,
                        onClick = {
                            selectedLocalityFilter = if (selectedLocalityFilter == LocalityKind.VILLAGE) {
                                null
                            } else {
                                LocalityKind.VILLAGE
                            }
                        },
                        testTag = "oobe_filter_village"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Silky 60 FPS GPU-Accelerated Drilldown Transitions (İl <-> İlçe <-> Mahalle/Köy <-> Arama)
        AnimatedContent(
            targetState = stageKey,
            transitionSpec = {
                if (targetState.depth == 3 || initialState.depth == 3) {
                    fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                } else {
                    val forward = targetState.depth >= initialState.depth
                    val enterSlide = slideInHorizontally(
                        animationSpec = tween(240, easing = LocationMotionEase)
                    ) { w -> if (forward) (w * 0.24f).toInt() else -(w * 0.24f).toInt() }
                    val exitSlide = slideOutHorizontally(
                        animationSpec = tween(170, easing = FastOutSlowInEasing)
                    ) { w -> if (forward) -(w * 0.16f).toInt() else (w * 0.16f).toInt() }
                    (enterSlide + scaleIn(
                        initialScale = 0.975f,
                        animationSpec = tween(240, easing = LocationMotionEase)
                    ) + fadeIn(tween(200))) togetherWith (exitSlide + fadeOut(tween(130)))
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
                                key = { index, place -> "oobe_place_${index}_${place.id}" }
                            ) { index, place ->
                                val visual = locationCategoryVisual(badgeLabel = place.badgeLabel, isDark = true)
                                MinimalLocationRow(
                                    index = index,
                                    badgeText = null,
                                    iconRes = if (place.localityName != null) {
                                        R.drawable.ic_vakit_village
                                    } else {
                                        R.drawable.ic_vakit_pin
                                    },
                                    categoryVisual = visual,
                                    title = place.title,
                                    caption = place.subtitle,
                                    trailingTag = place.badgeLabel,
                                    showChevron = place.isProvinceDrilldown || place.isDistrictDrilldown,
                                    onClick = { onConfirmPlaceResult(place) },
                                    testTag = "oobe_place_${place.id}",
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }

                    2 -> {
                        val centerItems = state.pickerLocalities.filter { it.kind == LocalityKind.CENTER }
                        val neighborhoods = state.pickerLocalities.filter { it.kind == LocalityKind.NEIGHBORHOOD }
                        val towns = state.pickerLocalities.filter { it.kind == LocalityKind.TOWN }
                        val villages = state.pickerLocalities.filter { it.kind == LocalityKind.VILLAGE }

                        // 1. Pinned District Center at very top
                        if (selectedLocalityFilter == null) {
                            itemsIndexed(
                                items = centerItems,
                                key = { index, loc -> "oobe_center_${index}_${loc.id}" }
                            ) { index, loc ->
                                val visual = locationCategoryVisual(kind = LocalityKind.CENTER, isDark = true)
                                MinimalLocationRow(
                                    index = index,
                                    badgeText = null,
                                    iconRes = R.drawable.ic_vakit_pin,
                                    categoryVisual = visual,
                                    title = loc.name,
                                    caption = "İlçe merkezi için doğrudan seç",
                                    trailingTag = "Merkez",
                                    showChevron = false,
                                    onClick = { onConfirmLocality(loc) },
                                    testTag = "oobe_locality_${loc.id}",
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }

                        if (state.isLoadingLocalities && state.pickerLocalities.size <= 1) {
                            item(key = "loc_loading") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = VakitBrandColors.EmeraldEnd
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Mahalle ve köyler yükleniyor...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = VakitBrandColors.TextSecondary
                                    )
                                }
                            }
                        }

                        // 2. Mahalleler (Sapphire Blue — FIRST right after Merkez!)
                        if (neighborhoods.isNotEmpty() &&
                            (selectedLocalityFilter == null || selectedLocalityFilter == LocalityKind.NEIGHBORHOOD)
                        ) {
                            val vis = locationCategoryVisual(kind = LocalityKind.NEIGHBORHOOD, isDark = true)
                            item(key = "hdr_neighborhoods") {
                                LocalitySectionHeader(
                                    title = "MAHALLELER",
                                    count = neighborhoods.size,
                                    accentColor = vis.accent
                                )
                            }
                            itemsIndexed(
                                items = neighborhoods,
                                key = { index, loc -> "oobe_mh_${index}_${loc.id}" }
                            ) { index, loc ->
                                MinimalLocationRow(
                                    index = index + 1,
                                    badgeText = vis.shortCode,
                                    iconRes = null,
                                    categoryVisual = vis,
                                    title = loc.name,
                                    caption = null,
                                    trailingTag = vis.label,
                                    showChevron = false,
                                    onClick = { onConfirmLocality(loc) },
                                    testTag = "oobe_locality_${loc.id}",
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }

                        // 3. Beldeler (Royal Violet)
                        if (towns.isNotEmpty() &&
                            (selectedLocalityFilter == null || selectedLocalityFilter == LocalityKind.TOWN)
                        ) {
                            val vis = locationCategoryVisual(kind = LocalityKind.TOWN, isDark = true)
                            item(key = "hdr_towns") {
                                LocalitySectionHeader(
                                    title = "BELDELER",
                                    count = towns.size,
                                    accentColor = vis.accent
                                )
                            }
                            itemsIndexed(
                                items = towns,
                                key = { index, loc -> "oobe_bl_${index}_${loc.id}" }
                            ) { index, loc ->
                                MinimalLocationRow(
                                    index = index + 1,
                                    badgeText = vis.shortCode,
                                    iconRes = null,
                                    categoryVisual = vis,
                                    title = loc.name,
                                    caption = null,
                                    trailingTag = vis.label,
                                    showChevron = false,
                                    onClick = { onConfirmLocality(loc) },
                                    testTag = "oobe_locality_${loc.id}",
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }

                        // 4. Köyler (Fresh Emerald Green)
                        if (villages.isNotEmpty() &&
                            (selectedLocalityFilter == null || selectedLocalityFilter == LocalityKind.VILLAGE)
                        ) {
                            val vis = locationCategoryVisual(kind = LocalityKind.VILLAGE, isDark = true)
                            item(key = "hdr_villages") {
                                LocalitySectionHeader(
                                    title = "KÖYLER",
                                    count = villages.size,
                                    accentColor = vis.accent
                                )
                            }
                            itemsIndexed(
                                items = villages,
                                key = { index, loc -> "oobe_ky_${index}_${loc.id}" }
                            ) { index, loc ->
                                MinimalLocationRow(
                                    index = index + 1,
                                    badgeText = vis.shortCode,
                                    iconRes = null,
                                    categoryVisual = vis,
                                    title = loc.name,
                                    caption = null,
                                    trailingTag = vis.label,
                                    showChevron = false,
                                    onClick = { onConfirmLocality(loc) },
                                    testTag = "oobe_locality_${loc.id}",
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }

                    1 -> {
                        if (state.isLoadingDistricts && state.pickerDistricts.isEmpty()) {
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
                                key = { index, d -> "oobe_dist_${index}_${d.province.plateCode}_${d.name}" }
                            ) { index, district ->
                                val isMerkez = district.name.equals("Merkez", ignoreCase = true)
                                val visual = if (isMerkez) {
                                    locationCategoryVisual(kind = LocalityKind.CENTER, isDark = true)
                                } else {
                                    locationCategoryVisual(badgeLabel = "İlçe", isDark = true)
                                }
                                MinimalLocationRow(
                                    index = index,
                                    badgeText = null,
                                    iconRes = if (isMerkez) R.drawable.ic_vakit_pin else R.drawable.ic_vakit_district,
                                    categoryVisual = visual,
                                    title = district.name,
                                    caption = if (isMerkez) "${district.province.province} il merkezi" else null,
                                    trailingTag = if (isMerkez) "Merkez" else null,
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
                            key = { index, province -> "oobe_prov_${index}_${province.id}" }
                        ) { index, province ->
                            MinimalLocationRow(
                                index = index,
                                badgeText = String.format(java.util.Locale.US, "%02d", province.plateCode),
                                iconRes = null,
                                categoryVisual = null,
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
private fun LocalitySectionHeader(
    title: String,
    count: Int,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(accentColor, CircleShape)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            ),
            color = accentColor
        )
        Text(
            text = "· $count",
            style = TabularTimeStyle.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = VakitBrandColors.TextSecondary
        )
    }
}

@Composable
private fun LocalityFilterChip(
    label: String,
    dotColor: Color?,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val activeAccent = dotColor ?: VakitBrandColors.WarmSand
    val bgColor by animateColorAsState(
        targetValue = if (selected) activeAccent.copy(alpha = 0.22f) else VakitBrandColors.ObsidianCard,
        animationSpec = tween(180),
        label = "loc_chip_bg_$testTag"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) activeAccent.copy(alpha = 0.72f) else VakitBrandColors.ObsidianBorder.copy(alpha = 0.65f),
        animationSpec = tween(180),
        label = "loc_chip_border_$testTag"
    )

    Surface(
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(dotColor, CircleShape)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) VakitBrandColors.TextPrimary else VakitBrandColors.TextSecondary
            )
        }
    }
}

@Composable
private fun MinimalLocationRow(
    index: Int,
    badgeText: String?,
    @DrawableRes iconRes: Int?,
    categoryVisual: LocationCategoryVisual?,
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
            stiffness = Spring.StiffnessHigh
        ),
        label = "row_press_scale"
    )

    // Ultra-crisp GPU-only micro-cascade for initial visible items (zero lag!)
    val shouldStagger = index < 7
    val enterAlpha = remember { Animatable(if (shouldStagger) 0f else 1f) }
    val enterOffsetY = remember { Animatable(if (shouldStagger) 12f else 0f) }

    LaunchedEffect(Unit) {
        if (!shouldStagger) return@LaunchedEffect
        delay(index * 10L)
        coroutineScope {
            launch { enterAlpha.animateTo(1f, tween(150, easing = FastOutSlowInEasing)) }
            launch { enterOffsetY.animateTo(0f, tween(180, easing = LocationMotionEase)) }
        }
    }

    val leadingBoxBg = categoryVisual?.softContainer ?: VakitBrandColors.ObsidianSurface
    val leadingContentTint = categoryVisual?.accent ?: VakitBrandColors.GunPaper.copy(alpha = 0.85f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VakitBrandColors.ObsidianCard,
        border = BorderStroke(
            width = 1.dp,
            color = categoryVisual?.accent?.copy(alpha = 0.22f)
                ?: VakitBrandColors.ObsidianBorder.copy(alpha = 0.55f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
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
                .padding(start = 10.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Leading color-coded category bar at the VERY START so Mahalle/Köy/Belde/Merkez are unmistakable
            if (categoryVisual != null) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(30.dp)
                        .clip(CircleShape)
                        .background(categoryVisual.accent)
                )
                Spacer(modifier = Modifier.width(10.dp))
            } else {
                Spacer(modifier = Modifier.width(4.dp))
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(leadingBoxBg, RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (badgeText != null) {
                    Text(
                        text = badgeText,
                        style = TabularTimeStyle.copy(
                            fontSize = if (badgeText.length > 2) 11.sp else 12.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = leadingContentTint,
                        maxLines = 1
                    )
                } else if (iconRes != null) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = leadingContentTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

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
                    color = categoryVisual?.softContainer ?: VakitBrandColors.ObsidianSurface
                ) {
                    Text(
                        text = trailingTag,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = categoryVisual?.accent ?: VakitBrandColors.TextSecondary,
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
            stiffness = Spring.StiffnessHigh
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
