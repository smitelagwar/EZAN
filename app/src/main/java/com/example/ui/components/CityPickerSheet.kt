package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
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
import com.example.ui.util.SyncDialogWindowBrightness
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

    val centerLocalities = remember(pickerLocalities) {
        pickerLocalities.filter { it.kind == LocalityKind.CENTER }
    }
    val otherLocalities = remember(pickerLocalities) {
        pickerLocalities
            .filter { it.kind != LocalityKind.CENTER }
            .sortedWith(
                compareBy<LocalityOption> {
                    when (it.kind) {
                        LocalityKind.NEIGHBORHOOD -> 0
                        LocalityKind.TOWN -> 1
                        LocalityKind.VILLAGE -> 2
                        LocalityKind.CENTER -> -1
                    }
                }.thenBy { it.name.lowercase(java.util.Locale("tr", "TR")) }
            )
    }

    val hasInnerBackStep = searchQuery.isNotBlank() || pickerDistrict != null || pickerProvince != null

    fun handleSheetBackStep() {
        when {
            searchQuery.isNotBlank() -> onSearchQueryChange("")
            pickerDistrict != null -> onBackToDistricts()
            pickerProvince != null -> onBackToProvinces()
        }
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
        SyncDialogWindowBrightness()
        // Step back one drilldown level on Android Back button / gesture instead of closing the sheet!
        // Locality -> Districts -> Provinces -> (then dismisses sheet on root)
        BackHandler(enabled = !isSavingLocation && hasInnerBackStep) {
            handleSheetBackStep()
        }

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
                // 1. Fixed-Height Animated Minimal Header + Back Step Arrow + Tactile GPS Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (hasInnerBackStep) {
                        IconButton(
                            onClick = { handleSheetBackStep() },
                            modifier = Modifier.testTag("sheet_header_back_btn")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_vakit_arrow_back),
                                contentDescription = "Önceki adıma dön",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = headerTitle,
                        transitionSpec = {
                            if (!animLevel.allowsMotion) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else if (!animLevel.allowsRichMotion) {
                                fadeIn(tween(100)) togetherWith fadeOut(tween(75))
                            } else {
                                (slideInVertically(tween(160, easing = VakitMotionEase)) { it / 2 } +
                                    fadeIn(tween(140))) togetherWith
                                    (slideOutVertically(tween(110)) { -it / 2 } + fadeOut(tween(90)))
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

                // 2. Fixed-Height Read-Only Turkey Preview Map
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

                Spacer(modifier = Modifier.height(10.dp))

                // 4. Clean Drilldown List (İl -> İlçe -> Merkez / Mahalle / Köy)
                AnimatedContent(
                    targetState = stageKey,
                    transitionSpec = {
                        if (!animLevel.allowsMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else if (!animLevel.allowsRichMotion || targetState.depth == 3 || initialState.depth == 3) {
                            fadeIn(tween(animLevel.duration(120, 80))) togetherWith fadeOut(tween(animLevel.duration(90, 60)))
                        } else {
                            val forward = targetState.depth >= initialState.depth
                            val enterSlide = slideInHorizontally(
                                animationSpec = tween(170, easing = VakitMotionEase)
                            ) { w -> if (forward) (w * 0.20f).toInt() else -(w * 0.20f).toInt() }
                            val exitSlide = slideOutHorizontally(
                                animationSpec = tween(115, easing = FastOutSlowInEasing)
                            ) { w -> if (forward) -(w * 0.14f).toInt() else (w * 0.14f).toInt() }
                            (enterSlide + fadeIn(tween(140))) togetherWith (exitSlide + fadeOut(tween(95)))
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
                                    ) { _, place ->
                                        AnimatedSheetLocationRow(
                                            leadingBadge = null,
                                            title = place.title,
                                            caption = place.subtitle,
                                            isPrimaryHighlight = false,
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
                                itemsIndexed(
                                    items = centerLocalities,
                                    key = { index, loc -> "sheet_center_${index}_${loc.id}" }
                                ) { _, loc ->
                                    val isCurrentLoc = selectedCity.locality == null &&
                                        selectedCity.diyanetIlceId != null &&
                                        selectedCity.diyanetIlceId == pickerDistrict?.ilceId
                                    AnimatedSheetLocationRow(
                                        leadingBadge = null,
                                        title = loc.name,
                                        caption = "İlçe merkezi",
                                        isPrimaryHighlight = true,
                                        isSelected = isCurrentLoc,
                                        showChevron = false,
                                        onClick = { onConfirmLocality(loc) },
                                        testTag = "sheet_district_center_${pickerDistrict?.name}",
                                        modifier = Modifier.animateItem()
                                    )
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
                                                text = "Yükleniyor...",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                itemsIndexed(
                                    items = otherLocalities,
                                    key = { index, loc -> "sheet_loc_${index}_${loc.id}" }
                                ) { _, loc ->
                                    val isCurrentLoc = selectedCity.locality.equals(loc.name, ignoreCase = true)
                                    AnimatedSheetLocationRow(
                                        leadingBadge = null,
                                        title = loc.name,
                                        caption = loc.kind.badgeLabel,
                                        isPrimaryHighlight = false,
                                        isSelected = isCurrentLoc,
                                        showChevron = false,
                                        onClick = { onConfirmLocality(loc) },
                                        testTag = "sheet_locality_${loc.id}",
                                        modifier = Modifier.animateItem()
                                    )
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
                                    ) { _, district ->
                                        val isMerkez = district.name.equals("Merkez", ignoreCase = true)
                                        val isCurrent = !district.ilceId.isNullOrBlank() &&
                                            district.ilceId == selectedCity.diyanetIlceId &&
                                            selectedCity.district.equals(district.name, ignoreCase = true)
                                        AnimatedSheetLocationRow(
                                            leadingBadge = null,
                                            title = district.name,
                                            caption = if (isMerkez) "${district.province.province} il merkezi" else null,
                                            isPrimaryHighlight = isMerkez,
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
                                ) { _, province ->
                                    val isCurrent = province.plateCode == selectedCity.plateCode
                                    AnimatedSheetLocationRow(
                                        leadingBadge = String.format(java.util.Locale.US, "%02d", province.plateCode),
                                        title = province.province,
                                        caption = null,
                                        isPrimaryHighlight = false,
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
private fun AnimatedSheetLocationRow(
    leadingBadge: String?,
    title: String,
    caption: String?,
    isPrimaryHighlight: Boolean,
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

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = when {
            isSelected -> green.copy(alpha = 0.12f)
            isPrimaryHighlight -> green.copy(alpha = 0.08f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (isSelected) 1.2.dp else 0.9.dp,
            color = when {
                isSelected -> green.copy(alpha = 0.65f)
                isPrimaryHighlight -> green.copy(alpha = 0.34f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .graphicsLayer {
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingBadge != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(
                            if (isSelected) green.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = leadingBadge,
                        style = TabularTimeStyle.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (isSelected) green else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.5.sp,
                        fontWeight = if (isSelected || isPrimaryHighlight) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!caption.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isPrimaryHighlight) green else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isSelected) {
                Spacer(modifier = Modifier.width(8.dp))
                VakitGreenCheckCircle(visible = true, size = 20.dp)
            }

            if (showChevron) {
                Spacer(modifier = Modifier.width(8.dp))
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
