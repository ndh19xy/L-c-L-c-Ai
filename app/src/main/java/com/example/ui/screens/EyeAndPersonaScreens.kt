package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.DoubleTapAction
import com.example.domain.model.EyeThemeCatalog
import com.example.domain.model.EyeThemePreset
import com.example.domain.model.FaceCustomization
import com.example.domain.model.MouthStyle
import com.example.domain.model.ParticleStyle
import com.example.domain.model.PersonalityConfig
import com.example.domain.model.PersonalityPreset
import com.example.domain.model.RobotFacePose
import com.example.domain.model.RobotMood
import com.example.domain.model.SavedCustomEyeTheme
import com.example.domain.model.WakeConfig
import com.example.ui.components.LacLacEmptyState
import com.example.ui.components.LivingRobotCanvas
import com.example.ui.components.ObsidianCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingToggleRow
import com.example.ui.components.StatusPill
import com.example.ui.components.VmcTopBar
import com.example.ui.theme.LacLacRadius
import com.example.ui.theme.LocalLacLacColors
import com.example.ui.theme.PlasmaViolet

// Screen 3: Eye Studio — 30 Eye Collection (100% Unlocked) + Search, Filter, Favorites, Live Stage, Apply, Reset
@Composable
fun EyeGalleryScreen(
    faceCustomization: FaceCustomization,
    favoriteEyeIds: Set<String>,
    robotName: String,
    pose: RobotFacePose,
    onSelectTheme: (FaceCustomization) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenAppearanceEditor: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf("Tất cả") }
    var previewMood by remember { mutableStateOf(RobotMood.HAPPY) }
    var stagedPreset by remember(faceCustomization.themeId) {
        mutableStateOf(EyeThemeCatalog.findById(faceCustomization.themeId))
    }

    val filters = listOf("Tất cả", "Yêu thích", "Robot", "Anime & Cute", "Fantasy", "Sci-Fi")
    val moodOptions = listOf(
        RobotMood.HAPPY to "Vui vẻ",
        RobotMood.IDLE to "Bình thường",
        RobotMood.CURIOUS to "Tò mò",
        RobotMood.SURPRISED to "Ngạc nhiên",
        RobotMood.SLEEPING to "Buồn ngủ"
    )

    val filteredPresets = remember(searchQuery, activeFilter, favoriteEyeIds) {
        EyeThemeCatalog.presets.filter { preset ->
            val matchesQuery = searchQuery.isBlank() ||
                preset.nameVi.contains(searchQuery, ignoreCase = true) ||
                preset.subtitleVi.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (activeFilter) {
                "Yêu thích" -> preset.id in favoriteEyeIds
                "Robot" -> preset.id in setOf("robot_classic", "emo_robot", "oled_minimal", "pixel_retro", "custom_gear", "sleepy_zzz")
                "Anime & Cute" -> preset.id in setOf("cute_baby", "anime_sparkle", "cat_slit", "kawaii_blush", "heart_cute", "cartoon_3d", "cute_monster")
                "Fantasy" -> preset.id in setOf("witch_rune", "dragon_ember", "magic_fantasy", "angel_halo", "sacred_flame", "frost_ice")
                "Sci-Fi" -> preset.id in setOf("cyberpunk_hud", "alien_glow", "hologram_3d", "galaxy_cosmos", "urban_neon", "future_ai", "energy_wave", "star_orbit", "lightning_storm", "cool_visor", "human_real")
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Eye Studio • 30 kiểu mắt",
                subtitle = "Đang dùng: ${EyeThemeCatalog.findById(faceCustomization.themeId).nameVi}",
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        onSelectTheme(
                            FaceCustomization(
                                themeId = "cute_baby",
                                mouthStyle = MouthStyle.ROUNDED_SMILE,
                                particleStyle = ParticleStyle.STAR_DUST
                            )
                        )
                    }) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "Khôi phục mặc định", tint = palette.textSecondary)
                    }
                    OutlinedButton(onClick = onOpenAppearanceEditor) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Chỉnh sâu")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Live Preview Stage
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(142.dp),
                shape = RoundedCornerShape(LacLacRadius.lg),
                border = BorderStroke(1.dp, palette.divider)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LivingRobotCanvas(
                        mood = previewMood,
                        pose = pose,
                        customization = if (stagedPreset.id == faceCustomization.themeId) {
                            faceCustomization
                        } else {
                            faceCustomization.copy(
                                themeId = stagedPreset.id,
                                customEyeColorHex = null,
                                rightEyeColorHex = null,
                                mouthStyle = stagedPreset.defaultMouth,
                                particleStyle = stagedPreset.defaultParticles
                            )
                        },
                        robotName = robotName,
                        interactive = false,
                        modifier = Modifier.fillMaxSize()
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(stagedPreset.nameVi, stagedPreset.primaryColor)
                        if (stagedPreset.id != faceCustomization.themeId) {
                            Button(
                                onClick = {
                                    onSelectTheme(
                                        faceCustomization.copy(
                                            themeId = stagedPreset.id,
                                            customEyeColorHex = null,
                                            rightEyeColorHex = null,
                                            customBackgroundHex = null,
                                            mouthStyle = stagedPreset.defaultMouth,
                                            particleStyle = stagedPreset.defaultParticles
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("Áp dụng", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            StatusPill("Đang sử dụng", palette.success, leadingDot = true)
                        }
                    }
                }
            }

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Tìm kiếm kiểu mắt (Anime, Rồng, Cyber...)") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Xóa tìm kiếm")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(LacLacRadius.md),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )

            // Category filters
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filters.forEach { f ->
                    val sel = activeFilter == f
                    Surface(
                        shape = RoundedCornerShape(LacLacRadius.pill),
                        color = if (sel) palette.accent.copy(alpha = 0.16f) else palette.surface,
                        border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider),
                        modifier = Modifier
                            .height(38.dp)
                            .clickable { activeFilter = f }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(f, style = MaterialTheme.typography.labelMedium, color = if (sel) palette.accent else palette.textSecondary)
                        }
                    }
                }
            }

            // Preview Mood pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Cảm xúc:", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                moodOptions.forEach { (m, label) ->
                    val sel = previewMood == m
                    Surface(
                        shape = RoundedCornerShape(LacLacRadius.pill),
                        color = if (sel) palette.surfaceElevated else palette.surface,
                        border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider),
                        modifier = Modifier
                            .height(32.dp)
                            .clickable { previewMood = m }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = if (sel) palette.accent else palette.textSecondary)
                        }
                    }
                }
            }

            if (filteredPresets.isEmpty()) {
                Box(modifier = Modifier.padding(16.dp)) {
                    LacLacEmptyState(
                        icon = Icons.Default.Search,
                        title = "Không tìm thấy kiểu mắt phù hợp",
                        description = "Hãy thử từ khóa khác hoặc chuyển về bộ lọc Tất cả để xem đủ 30 phong cách mắt.",
                        actionLabel = "Xem tất cả 30 kiểu mắt",
                        onAction = {
                            searchQuery = ""
                            activeFilter = "Tất cả"
                        }
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 158.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredPresets, key = { it.id }) { preset ->
                        EyePresetCard(
                            preset = preset,
                            isActive = faceCustomization.themeId == preset.id,
                            isStaged = stagedPreset.id == preset.id,
                            isFavorite = preset.id in favoriteEyeIds,
                            previewMood = previewMood,
                            robotName = robotName,
                            onSelect = {
                                stagedPreset = preset
                                onSelectTheme(
                                    faceCustomization.copy(
                                        themeId = preset.id,
                                        customEyeColorHex = null,
                                        rightEyeColorHex = null,
                                        customBackgroundHex = null,
                                        mouthStyle = preset.defaultMouth,
                                        particleStyle = preset.defaultParticles
                                    )
                                )
                            },
                            onToggleFavorite = { onToggleFavorite(preset.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EyePresetCard(
    preset: EyeThemePreset,
    isActive: Boolean,
    isStaged: Boolean,
    isFavorite: Boolean,
    previewMood: RobotMood,
    robotName: String,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val palette = LocalLacLacColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("eye_theme_${preset.id}"),
        shape = RoundedCornerShape(LacLacRadius.lg),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(
            width = if (isActive || isStaged) 2.dp else 1.dp,
            color = if (isActive) preset.primaryColor else if (isStaged) palette.accent else palette.divider
        )
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(98.dp)
                    .clip(RoundedCornerShape(LacLacRadius.md))
            ) {
                LivingRobotCanvas(
                    mood = previewMood,
                    pose = RobotFacePose(breathPhase = 0.5f),
                    customization = FaceCustomization(
                        themeId = preset.id,
                        mouthStyle = preset.defaultMouth,
                        particleStyle = ParticleStyle.NONE
                    ),
                    robotName = robotName,
                    interactive = false,
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Yêu thích",
                        tint = if (isFavorite) Color(0xFFFF5C8D) else Color(0xCCFFFFFF),
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (isActive) {
                    Surface(
                        shape = CircleShape,
                        color = preset.primaryColor,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Check, contentDescription = "Đang dùng", tint = Color.Black, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
            Text(preset.nameVi, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(preset.subtitleVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// Screen 4: Eye Studio Deep Editor (Left/Right Eye Color, Size, Spacing, Pupil, Glow, Gaze, Blink, Speed, Emotion, Particles, Mouth, Blush, SoundWave, Background, Save Custom Theme)
@Composable
fun AppearanceEditorScreen(
    faceCustomization: FaceCustomization,
    savedCustomThemes: List<SavedCustomEyeTheme>,
    robotName: String,
    pose: RobotFacePose,
    onUpdateFace: (FaceCustomization) -> Unit,
    onSaveCustomTheme: (String) -> Unit,
    onDeleteCustomTheme: (String) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    val swatches = listOf(
        null to "Mặc định",
        0xFF00D9F5L to "Cyan",
        0xFF2EE6A6L to "Ngọc",
        0xFF8B7CFFL to "Tím",
        0xFFFF5C8DL to "Hồng",
        0xFFFFB020L to "Vàng",
        0xFFFF5722L to "Cam lửa",
        0xFFF5F7FAL to "Trắng"
    )
    val bgSwatches = listOf(
        null to "Mặc định",
        0xFF000000L to "AMOLED",
        0xFF060B16L to "Xanh đêm",
        0xFF10071AL to "Tím sâu",
        0xFF03120EL to "Lục bảo"
    )
    var previewMood by remember { mutableStateOf(RobotMood.IDLE) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var newThemeName by remember { mutableStateOf("") }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = palette.surfaceElevated,
            title = { Text("Lưu theme cá nhân", color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = newThemeName,
                    onValueChange = { newThemeName = it },
                    label = { Text("Tên theme của anh") },
                    placeholder = { Text(EyeThemeCatalog.findById(faceCustomization.themeId).nameVi) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = newThemeName.trim().ifBlank {
                            "${EyeThemeCatalog.findById(faceCustomization.themeId).nameVi} (Cá nhân)"
                        }
                        onSaveCustomTheme(name)
                        newThemeName = ""
                        showSaveDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) { Text("Lưu lại") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Hủy") }
            }
        )
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Eye Studio • Trình chỉnh sâu",
                subtitle = EyeThemeCatalog.findById(faceCustomization.themeId).nameVi,
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        onUpdateFace(
                            FaceCustomization(themeId = faceCustomization.themeId)
                        )
                    }) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "Đặt lại thông số", tint = palette.textSecondary)
                    }
                    OutlinedButton(
                        onClick = { showSaveDialog = true },
                        modifier = Modifier.testTag("save_custom_theme_button")
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Lưu theme")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(LacLacRadius.xl),
                    border = BorderStroke(1.dp, palette.divider),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(195.dp)
                ) {
                    LivingRobotCanvas(
                        mood = previewMood,
                        pose = pose,
                        customization = faceCustomization,
                        robotName = robotName,
                        interactive = false,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Cảm xúc & Hướng nhìn xem trước", Icons.Default.Mood)
                    val previewMoods = listOf(
                        RobotMood.IDLE to "Bình thường",
                        RobotMood.HAPPY to "Vui vẻ",
                        RobotMood.CURIOUS to "Tò mò",
                        RobotMood.SURPRISED to "Ngạc nhiên",
                        RobotMood.SPEAKING to "Đang nói",
                        RobotMood.SAD to "Buồn",
                        RobotMood.ANGRY to "Giận nhẹ",
                        RobotMood.SLEEPING to "Buồn ngủ"
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        previewMoods.forEach { (m, label) ->
                            val sel = previewMood == m
                            Surface(
                                shape = RoundedCornerShape(LacLacRadius.pill),
                                color = if (sel) palette.accent.copy(alpha = 0.16f) else palette.background,
                                border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider),
                                modifier = Modifier
                                    .height(38.dp)
                                    .clickable { previewMood = m }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = if (sel) palette.accent else palette.textSecondary)
                                }
                            }
                        }
                    }
                    SliderRow("Hướng nhìn ngang (Trái ↔ Phải)", faceCustomization.gazeOffsetX, -1.0f..1.0f) {
                        onUpdateFace(faceCustomization.copy(gazeOffsetX = it))
                    }
                    SliderRow("Hướng nhìn dọc (Lên ↕ Xuống)", faceCustomization.gazeOffsetY, -1.0f..1.0f) {
                        onUpdateFace(faceCustomization.copy(gazeOffsetY = it))
                    }
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Màu mắt trái & phải • Nền", Icons.Default.Palette)
                    Text("Màu mắt trái (hoặc đồng bộ hai mắt)", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                    ColorSwatchRow(
                        swatches = swatches,
                        selectedHex = faceCustomization.customEyeColorHex,
                        defaultColor = EyeThemeCatalog.findById(faceCustomization.themeId).primaryColor,
                        onSelect = { onUpdateFace(faceCustomization.copy(customEyeColorHex = it)) }
                    )

                    Text("Màu mắt phải (để Mặc định nếu muốn giống mắt trái)", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                    ColorSwatchRow(
                        swatches = swatches,
                        selectedHex = faceCustomization.rightEyeColorHex,
                        defaultColor = faceCustomization.customEyeColorHex?.let { Color(it) }
                            ?: EyeThemeCatalog.findById(faceCustomization.themeId).primaryColor,
                        onSelect = { onUpdateFace(faceCustomization.copy(rightEyeColorHex = it)) }
                    )

                    Text("Màu nền khuôn mặt", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                    ColorSwatchRow(
                        swatches = bgSwatches,
                        selectedHex = faceCustomization.customBackgroundHex,
                        defaultColor = EyeThemeCatalog.findById(faceCustomization.themeId).backgroundColor,
                        onSelect = { onUpdateFace(faceCustomization.copy(customBackgroundHex = it)) }
                    )
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Kích thước • Đồng tử • Tốc độ & Phát sáng", Icons.Default.Tune)
                    SliderRow("Kích thước mắt", faceCustomization.eyeScale, 0.7f..1.35f) {
                        onUpdateFace(faceCustomization.copy(eyeScale = it))
                    }
                    SliderRow("Khoảng cách hai mắt", faceCustomization.eyeSpacing, 0.7f..1.4f) {
                        onUpdateFace(faceCustomization.copy(eyeSpacing = it))
                    }
                    SliderRow("Kích thước đồng tử", faceCustomization.pupilScale, 0.6f..1.4f) {
                        onUpdateFace(faceCustomization.copy(pupilScale = it))
                    }
                    SliderRow("Tốc độ chớp mắt", faceCustomization.blinkSpeed, 0.5f..2.0f) {
                        onUpdateFace(faceCustomization.copy(blinkSpeed = it))
                    }
                    SliderRow("Tốc độ chuyển động", faceCustomization.animationSpeed, 0.5f..1.8f) {
                        onUpdateFace(faceCustomization.copy(animationSpeed = it))
                    }
                    SliderRow("Độ phát sáng (Glow)", faceCustomization.glowIntensity, 0f..1f) {
                        onUpdateFace(faceCustomization.copy(glowIntensity = it))
                    }
                    SliderRow("Độ sáng màn hình mắt", faceCustomization.brightness, 0.25f..1.0f) {
                        onUpdateFace(faceCustomization.copy(brightness = it))
                    }
                    SliderRow("Cường độ cảm xúc", faceCustomization.expressionIntensity, 0.5f..1.4f) {
                        onUpdateFace(faceCustomization.copy(expressionIntensity = it))
                    }
                }
            }

            item {
                ObsidianCard {
                    SettingToggleRow(
                        title = "Hiển thị miệng robot",
                        description = "Đồng bộ chuyển động miệng theo nhịp giọng nói",
                        checked = faceCustomization.showMouth,
                        onCheckedChange = { onUpdateFace(faceCustomization.copy(showMouth = it)) }
                    )
                    SettingToggleRow(
                        title = "Má hồng biểu cảm",
                        description = "Thêm nét ửng hồng đáng yêu khi vui hoặc trò chuyện",
                        checked = faceCustomization.showBlush,
                        onCheckedChange = { onUpdateFace(faceCustomization.copy(showBlush = it)) }
                    )
                    SettingToggleRow(
                        title = "Sóng âm đồng bộ",
                        description = "Hiển thị dải sóng âm phía dưới khi Lạc Lạc nghe hoặc nói",
                        checked = faceCustomization.showSoundWave,
                        onCheckedChange = { onUpdateFace(faceCustomization.copy(showSoundWave = it)) }
                    )

                    Text("Kiểu miệng", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MouthStyle.entries.forEach { m ->
                            val sel = faceCustomization.mouthStyle == m
                            Surface(
                                shape = RoundedCornerShape(LacLacRadius.pill),
                                color = if (sel) palette.accent.copy(alpha = 0.16f) else palette.background,
                                border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider),
                                modifier = Modifier
                                    .height(38.dp)
                                    .clickable { onUpdateFace(faceCustomization.copy(mouthStyle = m)) }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                    Text(m.displayNameVi, style = MaterialTheme.typography.labelSmall, color = if (sel) palette.accent else palette.textSecondary)
                                }
                            }
                        }
                    }

                    Text("Hiệu ứng hạt xung quanh", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ParticleStyle.entries.forEach { p ->
                            val sel = faceCustomization.particleStyle == p
                            Surface(
                                shape = RoundedCornerShape(LacLacRadius.pill),
                                color = if (sel) palette.accent.copy(alpha = 0.16f) else palette.background,
                                border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider),
                                modifier = Modifier
                                    .height(38.dp)
                                    .clickable { onUpdateFace(faceCustomization.copy(particleStyle = p)) }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                    Text(p.displayNameVi, style = MaterialTheme.typography.labelSmall, color = if (sel) palette.accent else palette.textSecondary)
                                }
                            }
                        }
                    }
                }
            }

            item {
                ObsidianCard(highlightColor = PlasmaViolet) {
                    SectionHeader("Theme cá nhân đã lưu (${savedCustomThemes.size})", Icons.Default.BookmarkAdd, PlasmaViolet)
                    Button(
                        onClick = { showSaveDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                    ) {
                        Text("Lưu cấu hình mắt hiện tại thành Theme cá nhân", fontWeight = FontWeight.Bold)
                    }
                    if (savedCustomThemes.isEmpty()) {
                        Text(
                            text = "Chưa có theme cá nhân nào. Anh hãy tùy chỉnh màu mắt, đồng tử, chớp mắt rồi nhấn Lưu theme nhé.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    } else {
                        savedCustomThemes.forEach { saved ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onUpdateFace(saved.customization) },
                                shape = RoundedCornerShape(LacLacRadius.md),
                                color = palette.background,
                                border = BorderStroke(1.dp, palette.divider)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(saved.label, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                        Text(
                                            "${EyeThemeCatalog.findById(saved.customization.themeId).nameVi} • Cỡ ${"%.2f".format(saved.customization.eyeScale)} • Chớp ${"%.1f".format(saved.customization.blinkSpeed)}x",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary
                                        )
                                    }
                                    IconButton(onClick = { onDeleteCustomTheme(saved.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Xóa theme", tint = palette.error)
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
private fun ColorSwatchRow(
    swatches: List<Pair<Long?, String>>,
    selectedHex: Long?,
    defaultColor: Color,
    onSelect: (Long?) -> Unit
) {
    val palette = LocalLacLacColors.current
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        swatches.forEach { (hex, label) ->
            val selected = selectedHex == hex
            val dotColor = hex?.let { Color(it) } ?: defaultColor
            Surface(
                shape = RoundedCornerShape(LacLacRadius.pill),
                color = if (selected) palette.accent.copy(alpha = 0.16f) else palette.background,
                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) palette.accent else palette.divider),
                modifier = Modifier
                    .height(38.dp)
                    .clickable { onSelect(hex) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(shape = CircleShape, color = dotColor, modifier = Modifier.size(12.dp), border = BorderStroke(1.dp, palette.divider)) {}
                    Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) palette.accent else palette.textPrimary)
                }
            }
        }
    }
}

// Screen 5: Personality Studio (10 Presets + Live Dialogue Preview)
@Composable
fun PersonalityScreen(
    personality: PersonalityConfig,
    robotName: String,
    onUpdatePersonality: (PersonalityConfig) -> Unit,
    onUpdateRobotName: (String) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    var draftRobotName by remember(robotName) { mutableStateOf(robotName) }
    var robotPronoun by remember(personality.robotPronoun) { mutableStateOf(personality.robotPronoun) }
    var userAddress by remember(personality.userAddress) { mutableStateOf(personality.userAddress) }
    var userName by remember(personality.userName) { mutableStateOf(personality.userName) }
    var style by remember(personality.speakingStyle) { mutableStateOf(personality.speakingStyle) }
    var customPrompt by remember(personality.customSystemPrompt) { mutableStateOf(personality.customSystemPrompt) }

    val activePreset = PersonalityPreset.entries.firstOrNull { it.id == personality.presetId } ?: PersonalityPreset.CUTE_BABY
    val sampleReply = when (activePreset) {
        PersonalityPreset.CUTE_BABY -> "Dạ $robotPronoun chào $userAddress $userName! Hôm nay $userAddress thấy trong người thế nào, để $robotPronoun pha chút năng lượng tích cực cùng $userAddress nha."
        PersonalityPreset.PLAYFUL -> "Hế lô $userAddress $userName! Đừng căng thẳng quá nhé, có $robotPronoun ở đây phụ $userAddress xử lý mọi việc nhanh gọn lẹ luôn nè!"
        PersonalityPreset.GENTLE -> "$userAddress $userName ơi, nếu hôm nay có nhiều việc quá thì cứ nghỉ một chút nhé. $robotPronoun luôn sẵn sàng lắng nghe và hỗ trợ $userAddress."
        PersonalityPreset.HUMOROUS -> "Báo cáo $userAddress $userName: bộ não số của $robotPronoun đang hoạt động hết công suất, sẵn sàng vừa làm việc vừa kể chuyện cười giảm stress ạ!"
        PersonalityPreset.PRO_ASSISTANT -> "Chào $userAddress $userName. Tôi đã sẵn sàng tổng hợp lịch trình, tài liệu và thực hiện các tác vụ ưu tiên theo yêu cầu của $userAddress."
        PersonalityPreset.WORK_COACH -> "$userAddress $userName đừng quên kiểm tra danh sách việc quan trọng hôm nay nhé. Hãy chọn 1 đầu việc để bắt đầu ngay cùng $robotPronoun."
        PersonalityPreset.BEST_FRIEND -> "Nghe đây $userName ơi, hôm nay có chuyện gì vui hay mệt kể $robotPronoun nghe đi, $robotPronoun ngồi nghe hết cùng $userAddress."
        PersonalityPreset.COOL_ROBOT -> "Sẵn sàng. Hãy nêu yêu cầu ngắn gọn, $robotPronoun sẽ xử lý chính xác cho $userAddress."
        PersonalityPreset.ENERGETIC -> "Chào ngày mới rực rỡ $userAddress $userName! Cùng $robotPronoun bứt phá mục tiêu hôm nay nhé!"
        PersonalityPreset.CUSTOM -> customPrompt.ifBlank { "Xin chào $userAddress $userName, $robotPronoun là $draftRobotName!" }
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Personality Studio",
                subtitle = "10 phong cách tính cách • Đồng bộ trực tiếp với AI Engine",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ObsidianCard(highlightColor = palette.accent) {
                    SectionHeader("Xem trước hội thoại mẫu")
                    Text(
                        text = "$userAddress $userName: \"Hôm nay mình có nhiều việc quá.\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(LacLacRadius.md),
                        color = palette.surfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${draftRobotName.ifBlank { robotName }} (${activePreset.nameVi})", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                            Text(sampleReply, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        }
                    }
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Chọn phong cách (${PersonalityPreset.entries.size})", Icons.Default.Psychology)
                    PersonalityPreset.entries.forEach { preset ->
                        val selected = personality.presetId == preset.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdatePersonality(personality.copy(presetId = preset.id)) },
                            shape = RoundedCornerShape(LacLacRadius.md),
                            color = if (selected) palette.accent.copy(alpha = 0.14f) else palette.background,
                            border = BorderStroke(1.dp, if (selected) palette.accent else palette.divider)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(preset.nameVi, style = MaterialTheme.typography.titleSmall, color = if (selected) palette.accent else palette.textPrimary)
                                Text(preset.descriptionVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                        }
                    }
                }
            }

            item {
                ObsidianCard {
                    SectionHeader("Tên trợ lý, Xưng hô & Giọng điệu")
                    OutlinedTextField(
                        value = draftRobotName,
                        onValueChange = { draftRobotName = it },
                        label = { Text("Tên trợ lý") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = robotPronoun,
                            onValueChange = { robotPronoun = it },
                            label = { Text("Trợ lý xưng") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = userAddress,
                            onValueChange = { userAddress = it },
                            label = { Text("Gọi chủ nhân là") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = userName,
                        onValueChange = { userName = it },
                        label = { Text("Tên chủ nhân") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = style,
                        onValueChange = { style = it },
                        label = { Text("Phong cách giao tiếp") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    SliderRow("Độ hài hước", personality.humorLevel, 0f..1f) {
                        onUpdatePersonality(personality.copy(humorLevel = it))
                    }
                    SliderRow("Độ dài câu trả lời", personality.verbosity, 0f..1f) {
                        onUpdatePersonality(personality.copy(verbosity = it))
                    }
                    SliderRow("Mức độ chủ động", personality.proactivity, 0f..1f) {
                        onUpdatePersonality(personality.copy(proactivity = it))
                    }
                    OutlinedTextField(
                        value = customPrompt,
                        onValueChange = { customPrompt = it },
                        label = { Text("System Prompt cá nhân") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onUpdateRobotName(draftRobotName.trim().ifBlank { "Lạc Lạc" })
                            onUpdatePersonality(
                                personality.copy(
                                    robotPronoun = robotPronoun.ifBlank { "em" },
                                    userAddress = userAddress.ifBlank { "anh" },
                                    userName = userName.ifBlank { "Anh" },
                                    speakingStyle = style,
                                    customSystemPrompt = customPrompt
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_personality_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                    ) {
                        Text("Lưu & Áp dụng tính cách", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// Screen 6: Name & Wake System
@Composable
fun WakeSettingsScreen(
    wake: WakeConfig,
    isFgsRunning: Boolean,
    onUpdateWake: (WakeConfig) -> Unit,
    onToggleFgs: (Boolean) -> Unit,
    onTestWakePhrase: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalLacLacColors.current
    var name by remember(wake.robotName) { mutableStateOf(wake.robotName) }
    var phrase by remember(wake.wakePhrase) { mutableStateOf(wake.wakePhrase) }
    val presetPhrases = listOf("Lạc Lạc ơi", "Em bé ơi", "VMC ơi", "Trợ lý ơi", "Bé yêu ơi")

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Từ khóa đánh thức",
                subtitle = "Giọng nói trên thiết bị + Cảm ứng chạm",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ObsidianCard {
                    SectionHeader("Đặt tên & Câu gọi", Icons.Default.RecordVoiceOver)
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Tên robot") },
                        modifier = Modifier.fillMaxWidth().testTag("robot_name_input")
                    )
                    OutlinedTextField(
                        value = phrase,
                        onValueChange = { phrase = it },
                        label = { Text("Câu gọi đánh thức") },
                        modifier = Modifier.fillMaxWidth().testTag("wake_phrase_input")
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presetPhrases.forEach { p ->
                            Surface(
                                shape = RoundedCornerShape(LacLacRadius.pill),
                                color = if (phrase == p) palette.accent.copy(alpha = 0.16f) else palette.background,
                                border = BorderStroke(1.dp, if (phrase == p) palette.accent else palette.divider),
                                modifier = Modifier
                                    .height(38.dp)
                                    .clickable { phrase = p }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                    Text(p, style = MaterialTheme.typography.labelSmall, color = if (phrase == p) palette.accent else palette.textSecondary)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                onUpdateWake(wake.copy(robotName = name.ifBlank { "Lạc Lạc" }, wakePhrase = phrase.ifBlank { "Lạc Lạc ơi" }))
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                        ) {
                            Text("Lưu tên & câu gọi")
                        }
                        OutlinedButton(onClick = onTestWakePhrase) {
                            Text("Thử gọi ngay")
                        }
                    }
                }
            }

            item {
                ObsidianCard {
                    SliderRow("Độ nhạy nhận diện câu gọi", wake.sensitivity, 0.3f..0.95f) {
                        onUpdateWake(wake.copy(sensitivity = it))
                    }
                    SliderRow("Thời gian chờ hội thoại (${wake.conversationTimeoutSec}s)", wake.conversationTimeoutSec.toFloat(), 10f..60f) {
                        onUpdateWake(wake.copy(conversationTimeoutSec = it.toInt()))
                    }
                    SliderRow("Tự ngủ khi không tương tác (${wake.autoSleepAfterSec}s)", wake.autoSleepAfterSec.toFloat(), 30f..300f) {
                        onUpdateWake(wake.copy(autoSleepAfterSec = it.toInt()))
                    }
                }
            }

            item {
                ObsidianCard(highlightColor = palette.warning) {
                    SettingToggleRow(
                        title = "Dịch vụ nghe nền (Foreground Service)",
                        description = "Hiển thị thông báo trạng thái micro & nút tắt nhanh. Không ghi âm lén hay gửi âm thanh liên tục lên mạng.",
                        checked = isFgsRunning,
                        onCheckedChange = { enabled ->
                            onUpdateWake(wake.copy(backgroundListeningEnabled = enabled))
                            onToggleFgs(enabled)
                        }
                    )
                    Text(
                        text = "Lưu ý pin: Chạm vào khuôn mặt robot để nói luôn tiết kiệm pin nhất (0% hao hụt nền).",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.warning
                    )
                }
            }

            item {
                ObsidianCard {
                    SettingToggleRow(
                        title = "Đánh thức bằng chạm mặt",
                        description = "Chạm khuôn mặt để nghe/dừng, nhấn giữ để mở chế độ nhanh",
                        checked = wake.touchToWakeEnabled,
                        onCheckedChange = { onUpdateWake(wake.copy(touchToWakeEnabled = it)) }
                    )
                    Text("Thao tác chạm hai lần (Double Tap)", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                    DoubleTapAction.entries.forEach { act ->
                        val sel = wake.doubleTapAction == act
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdateWake(wake.copy(doubleTapAction = act)) },
                            shape = RoundedCornerShape(LacLacRadius.md),
                            color = if (sel) palette.accent.copy(alpha = 0.14f) else palette.background,
                            border = BorderStroke(1.dp, if (sel) palette.accent else palette.divider)
                        ) {
                            Text(
                                text = act.labelVi,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (sel) palette.accent else palette.textPrimary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val palette = LocalLacLacColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Text("%.2f".format(value), style = MaterialTheme.typography.labelMedium, color = palette.accent)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onValueChange, valueRange = range)
    }
}
