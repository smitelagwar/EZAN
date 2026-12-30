package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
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
 * Silky 60 FPS GPU-animated Location Picker Modal matching OnboardingLocationStep 1-to-1:
 * color-coded leading category strips (Mahalle = Blue, Belde = Violet, Köy = Green, Merkez = Gold),
 * Mahalle -> Belde -> Köy section grouping, quick filter chips, and Light/Dark adaptation.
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
    onDismiss: () -> Unit,
    pickerMapLat: Double? = null,
    pickerMapLon: Double? = null,
    isResolvingMapCoords: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val green = vakitSuccessGreen()
    val animLevel = LocalAnimationLevel.current
    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val isSearching = searchQuery.trim().length >= 2

    var selectedLocalityFilter by remember(pickerDistrict?.name, pickerProvince?.plateCode) {
        mutableStateOf<LocalityKind?>(null)
    }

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
        pickerDistrict != null -> {
            if (pickerDistrict.name.equals("Merkez", ignoreCase = true)) {
                "${pickerProvince?.province.orEmpty()} Merkez"
            } else {
                pickerDistrict.name
            }
        }
        pickerProvince != null -> pickerProvince.province
        else -> "Konum"
    }

    val neighborhoodCount = remember(pickerLocalities) {
        pickerLocalities.count { it.kind == LocalityKind.NEIGHBORHOOD }
    }
    val townCount = remember(pickerLocalities) {
        pickerLocalities.count { it.kind == LocalityKind.TOWN }
    }
    val villageCount = remember(pickerLocalities) {
        pickerLocalities.count { it.kind == LocalityKind.VILLAGE }
    }
    val showLocalityCategoryChips = !isSearching &&
        stageKey.depth == 2 &&
        (neighborhoodCount > 0 || townCount > 0 || villageCount > 0)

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
                // 1. Fixed-Height Animated Minimal Header + Tactile GPS Pill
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
                            if (!animLevel.allowsMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else if (!animLevel.allowsRichMotion) {
                                fadeIn(tween(110)) togetherWith fadeOut(tween(80))
                            } else {
                                (slideInVertically(tween(200, easing = VakitMotionEase)) { it / 2 } +
                                    fadeIn(tween(180))) togetherWith
                                    (slideOutVertically(tween(140)) { -it / 2 } + fadeOut(tween(120)))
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
                        borderColor = green.copy(alpha = 0.4f),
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
                            text = if (isDetectingLocation) "Bulunuyor" else "Konumum",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 2. Fixed-Height Live Interactive Turkey Map (never grows or shrinks)
                val sheetMapTarget = remember(
                    selectedCity,
                    pickerProvince,
                    pickerDistrict,
                    pickerMapLat,
                    pickerMapLon,
                    isResolvingMapCoords,
                    searchQuery,
                    searchResults
                ) {
                    buildPickerMapTarget(
                        isConfirmed = false,
                        selectedCity = selectedCity,
                        pickerProvince = pickerProvince,
                        pickerDistrict = pickerDistrict,
                        pickerMapLat = pickerMapLat,
                        pickerMapLon = pickerMapLon,
                        isResolvingMapCoords = isResolvingMapCoords,
                        searchQuery = searchQuery,
                        searchResults = searchResults,
                        overviewSubtitle = "Mevcut: ${selectedCity.displayName}"
                    )
                }

                InteractiveTurkeyMap(
                    target = sheetMapTarget,
                    isDarkMap = isDarkSurface,
                    onTapProvince = onSelectProvince,
                    onResetToTurkey = onBackToProvinces,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(184.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // 3. Fixed-Height Bottom Picker Container (locked size & position)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                ) {
                // Clean Pill Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "İl, ilçe, mahalle veya köy ara",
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
                        expandVertically(tween(animLevel.duration(200, 100), easing = VakitMotionEase)) +
                            fadeIn(tween(animLevel.duration(180, 90)))
                    } else EnterTransition.None,
                    exit = if (animLevel.allowsMotion) {
                        shrinkVertically(tween(animLevel.duration(150, 80))) +
                            fadeOut(tween(animLevel.duration(120, 60)))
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

                // 4. Color-Coded Category Legend & Quick Filter Chips
                AnimatedVisibility(
                    visible = showLocalityCategoryChips,
                    enter = expandVertically(tween(200, easing = VakitMotionEase)) + fadeIn(tween(170)),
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
                        SheetLocalityFilterChip(
                            label = "Tümü",
                            dotColor = null,
                            selected = selectedLocalityFilter == null,
                            onClick = { selectedLocalityFilter = null },
                            testTag = "sheet_filter_all"
                        )
                        if (neighborhoodCount > 0) {
                            val vis = locationCategoryVisual(kind = LocalityKind.NEIGHBORHOOD, isDark = isDarkSurface)
                            SheetLocalityFilterChip(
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
                                testTag = "sheet_filter_neighborhood"
                            )
                        }
                        if (townCount > 0) {
                            val vis = locationCategoryVisual(kind = LocalityKind.TOWN, isDark = isDarkSurface)
                            SheetLocalityFilterChip(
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
                                testTag = "sheet_filter_town"
                            )
                        }
                        if (villageCount > 0) {
                            val vis = locationCategoryVisual(kind = LocalityKind.VILLAGE, isDark = isDarkSurface)
                            SheetLocalityFilterChip(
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
                                testTag = "sheet_filter_village"
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 5. Silky 60 FPS GPU-Accelerated Drilldown Transitions
                AnimatedContent(
                    targetState = stageKey,
                    transitionSpec = {
                        if (!animLevel.allowsMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else if (!animLevel.allowsRichMotion || targetState.depth == 3 || initialState.depth == 3) {
                            fadeIn(tween(animLevel.duration(160, 100))) togetherWith fadeOut(tween(animLevel.duration(120, 70)))
                        } else {
                            val forward = targetState.depth >= initialState.depth
                            val enterSlide = slideInHorizontally(
                                animationSpec = tween(240, easing = VakitMotionEase)
                            ) { w -> if (forward) (w * 0.24f).toInt() else -(w * 0.24f).toInt() }
                            val exitSlide = slideOutHorizontally(
                                animationSpec = tween(170, easing = FastOutSlowInEasing)
                            ) { w -> if (forward) -(w * 0.16f).toInt() else (w * 0.16f).toInt() }
                            (enterSlide + scaleIn(
                                initialScale = 0.975f,
                                animationSpec = tween(240, easing = VakitMotionEase)
                            ) + fadeIn(tween(200))) togetherWith (exitSlide + fadeOut(tween(130)))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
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
                                        key = { index, place -> "sheet_place_${index}_${place.id}" }
                                    ) { index, place ->
                                        val visual = locationCategoryVisual(badgeLabel = place.badgeLabel, isDark = isDarkSurface)
                                        AnimatedSheetLocationRow(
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
                                            isSelected = false,
                                            showChevron = place.isProvinceDrilldown || place.isDistrictDrilldown,
                                            onClick = { onConfirmPlaceResult(place) },
                                            testTag = "sheet_place_${place.id}",
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }
                            }

                            2 -> {
                                val centerItems = pickerLocalities.filter { it.kind == LocalityKind.CENTER }
                                val neighborhoods = pickerLocalities.filter { it.kind == LocalityKind.NEIGHBORHOOD }
                                val towns = pickerLocalities.filter { it.kind == LocalityKind.TOWN }
                                val villages = pickerLocalities.filter { it.kind == LocalityKind.VILLAGE }

                                if (selectedLocalityFilter == null) {
                                    itemsIndexed(
                                        items = centerItems,
                                        key = { index, loc -> "sheet_center_${index}_${loc.id}" }
                                    ) { index, loc ->
                                        val isCurrentLoc = selectedCity.locality == null &&
                                            selectedCity.diyanetIlceId != null &&
                                            selectedCity.diyanetIlceId == pickerDistrict?.ilceId
                                        val vis = locationCategoryVisual(kind = LocalityKind.CENTER, isDark = isDarkSurface)
                                        AnimatedSheetLocationRow(
                                            index = index,
                                            badgeText = null,
                                            iconRes = R.drawable.ic_vakit_pin,
                                            categoryVisual = vis,
                                            title = loc.name,
                                            caption = "İlçe merkezi için doğrudan seç",
                                            trailingTag = "Merkez",
                                            isSelected = isCurrentLoc,
                                            showChevron = false,
                                            onClick = { onConfirmLocality(loc) },
                                            testTag = "sheet_district_center_${pickerDistrict?.name}",
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }

                                if (isLoadingLocalities && pickerLocalities.size <= 1) {
                                    item(key = "sheet_loc_loading") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 14.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = green
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Mahalle ve köyler yükleniyor...",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                if (neighborhoods.isNotEmpty() &&
                                    (selectedLocalityFilter == null || selectedLocalityFilter == LocalityKind.NEIGHBORHOOD)
                                ) {
                                    val vis = locationCategoryVisual(kind = LocalityKind.NEIGHBORHOOD, isDark = isDarkSurface)
                                    item(key = "sheet_hdr_neighborhoods") {
                                        SheetLocalitySectionHeader("MAHALLELER", neighborhoods.size, vis.accent)
                                    }
                                    itemsIndexed(
                                        items = neighborhoods,
                                        key = { index, loc -> "sheet_mh_${index}_${loc.id}" }
                                    ) { index, loc ->
                                        val isCurrentLoc = selectedCity.locality.equals(loc.name, ignoreCase = true)
                                        AnimatedSheetLocationRow(
                                            index = index + 1,
                                            badgeText = vis.shortCode,
                                            iconRes = null,
                                            categoryVisual = vis,
                                            title = loc.name,
                                            caption = null,
                                            trailingTag = vis.label,
                                            isSelected = isCurrentLoc,
                                            showChevron = false,
                                            onClick = { onConfirmLocality(loc) },
                                            testTag = "sheet_locality_${loc.id}",
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }

                                if (towns.isNotEmpty() &&
                                    (selectedLocalityFilter == null || selectedLocalityFilter == LocalityKind.TOWN)
                                ) {
                                    val vis = locationCategoryVisual(kind = LocalityKind.TOWN, isDark = isDarkSurface)
                                    item(key = "sheet_hdr_towns") {
                                        SheetLocalitySectionHeader("BELDELER", towns.size, vis.accent)
                                    }
                                    itemsIndexed(
                                        items = towns,
                                        key = { index, loc -> "sheet_bl_${index}_${loc.id}" }
                                    ) { index, loc ->
                                        val isCurrentLoc = selectedCity.locality.equals(loc.name, ignoreCase = true)
                                        AnimatedSheetLocationRow(
                                            index = index + 1,
                                            badgeText = vis.shortCode,
                                            iconRes = null,
                                            categoryVisual = vis,
                                            title = loc.name,
                                            caption = null,
                                            trailingTag = vis.label,
                                            isSelected = isCurrentLoc,
                                            showChevron = false,
                                            onClick = { onConfirmLocality(loc) },
                                            testTag = "sheet_locality_${loc.id}",
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }

                                if (villages.isNotEmpty() &&
                                    (selectedLocalityFilter == null || selectedLocalityFilter == LocalityKind.VILLAGE)
                                ) {
                                    val vis = locationCategoryVisual(kind = LocalityKind.VILLAGE, isDark = isDarkSurface)
                                    item(key = "sheet_hdr_villages") {
                                        SheetLocalitySectionHeader("KÖYLER", villages.size, vis.accent)
                                    }
                                    itemsIndexed(
                                        items = villages,
                                        key = { index, loc -> "sheet_ky_${index}_${loc.id}" }
                                    ) { index, loc ->
                                        val isCurrentLoc = selectedCity.locality.equals(loc.name, ignoreCase = true)
                                        AnimatedSheetLocationRow(
                                            index = index + 1,
                                            badgeText = vis.shortCode,
                                            iconRes = null,
                                            categoryVisual = vis,
                                            title = loc.name,
                                            caption = null,
                                            trailingTag = vis.label,
                                            isSelected = isCurrentLoc,
                                            showChevron = false,
                                            onClick = { onConfirmLocality(loc) },
                                            testTag = "sheet_locality_${loc.id}",
                                            modifier = Modifier.animateItem()
                                        )
                                    }
                                }
                            }

                            1 -> {
                                if (isLoadingDistricts && pickerDistricts.isEmpty()) {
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
                                        key = { index, d -> "sheet_dist_${index}_${d.province.plateCode}_${d.name}" }
                                    ) { index, district ->
                                        val isMerkez = district.name.equals("Merkez", ignoreCase = true)
                                        val visual = if (isMerkez) {
                                            locationCategoryVisual(kind = LocalityKind.CENTER, isDark = isDarkSurface)
                                        } else {
                                            locationCategoryVisual(badgeLabel = "İlçe", isDark = isDarkSurface)
                                        }
                                        val isCurrent = !district.ilceId.isNullOrBlank() &&
                                            district.ilceId == selectedCity.diyanetIlceId &&
                                            selectedCity.district.equals(district.name, ignoreCase = true)
                                        AnimatedSheetLocationRow(
                                            index = index,
                                            badgeText = null,
                                            iconRes = if (isMerkez) R.drawable.ic_vakit_pin else R.drawable.ic_vakit_district,
                                            categoryVisual = visual,
                                            title = district.name,
                                            caption = if (isMerkez) "${district.province.province} il merkezi" else null,
                                            trailingTag = if (isMerkez) "Merkez" else null,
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
                                    key = { index, province -> "sheet_prov_${index}_${province.id}" }
                                ) { index, province ->
                                    val isCurrent = province.plateCode == selectedCity.plateCode
                                    AnimatedSheetLocationRow(
                                        index = index,
                                        badgeText = String.format(java.util.Locale.US, "%02d", province.plateCode),
                                        iconRes = null,
                                        categoryVisual = null,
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
}

@Composable
private fun SheetLocalitySectionHeader(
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
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SheetLocalityFilterChip(
    label: String,
    dotColor: Color?,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val activeAccent = dotColor ?: vakitSuccessGreen()
    val bgColor by animateColorAsState(
        targetValue = if (selected) activeAccent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = tween(170),
        label = "sheet_chip_bg_$testTag"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) activeAccent.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        animationSpec = tween(170),
        label = "sheet_chip_border_$testTag"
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
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AnimatedSheetLocationRow(
    index: Int,
    badgeText: String?,
    @DrawableRes iconRes: Int?,
    categoryVisual: LocationCategoryVisual?,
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
                stiffness = Spring.StiffnessHigh
            )
        } else {
            snap()
        },
        label = "sheet_row_press"
    )

    val shouldStagger = animLevel.allowsRichMotion && index < 7
    val enterAlpha = remember { Animatable(if (shouldStagger) 0f else 1f) }
    val enterOffsetY = remember { Animatable(if (shouldStagger) 12f else 0f) }

    LaunchedEffect(shouldStagger) {
        if (!shouldStagger) {
            enterAlpha.snapTo(1f)
            enterOffsetY.snapTo(0f)
            return@LaunchedEffect
        }
        delay(index * 10L)
        coroutineScope {
            launch { enterAlpha.animateTo(1f, tween(150, easing = FastOutSlowInEasing)) }
            launch { enterOffsetY.animateTo(0f, tween(180, easing = VakitMotionEase)) }
        }
    }

    val leadingBoxBg = when {
        isSelected -> green.copy(alpha = 0.18f)
        categoryVisual != null -> categoryVisual.softContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val leadingTint = when {
        isSelected -> green
        categoryVisual != null -> categoryVisual.accent
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) green.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (isSelected) 1.2.dp else 0.9.dp,
            color = when {
                isSelected -> green.copy(alpha = 0.65f)
                categoryVisual != null -> categoryVisual.accent.copy(alpha = 0.24f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            }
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
                indication = androidx.compose.material3.ripple(),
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
            if (categoryVisual != null) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(30.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) green else categoryVisual.accent)
                )
                Spacer(modifier = Modifier.width(10.dp))
            } else {
                Spacer(modifier = Modifier.width(4.dp))
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(leadingBoxBg, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (badgeText != null) {
                    Text(
                        text = badgeText,
                        style = TabularTimeStyle.copy(
                            fontSize = if (badgeText.length > 2) 11.sp else 12.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = leadingTint,
                        maxLines = 1
                    )
                } else if (iconRes != null) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = leadingTint,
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
                    color = categoryVisual?.softContainer ?: MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = trailingTag,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = categoryVisual?.accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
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
