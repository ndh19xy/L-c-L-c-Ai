package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.EyeShapeStyle
import com.example.domain.model.EyeThemeCatalog
import com.example.domain.model.FaceCustomization
import com.example.domain.model.RobotFacePose
import com.example.domain.model.RobotMood
import com.example.ui.components.LacLacEmptyState
import com.example.ui.components.LivingRobotCanvas
import com.example.ui.components.ObsidianCard
import com.example.ui.components.StatusPill
import com.example.ui.components.VmcTopBar
import com.example.ui.navigation.VmcRoutes
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.LacLacRadius
import com.example.ui.theme.LocalLacLacColors
import com.example.ui.theme.NeonMint
import com.example.ui.theme.PlasmaViolet

private data class ThemeCollectionPack(
    val id: String,
    val titleVi: String,
    val category: String,
    val descriptionVi: String,
    val eyeIds: List<String>
)

private data class LibraryItem(
    val id: String,
    val titleVi: String,
    val category: String,
    val descriptionVi: String,
    val compatibilityVi: String,
    val effectTags: List<String>,
    val eyePresetId: String? = null,
    val pack: ThemeCollectionPack? = null,
    val previewMood: RobotMood = RobotMood.HAPPY,
    val targetRouteOnApply: String? = null
)

// Tab 3: Thư viện giao diện (Mở khóa toàn bộ 30 kiểu mắt & tài nguyên cá nhân cho Nguyễn Duy Hiếu)
@Composable
fun ThemeLibraryScreen(
    faceCustomization: FaceCustomization,
    favoriteEyeIds: Set<String>,
    robotName: String,
    pose: RobotFacePose,
    onApplyEyeTheme: (FaceCustomization) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenEyeGallery: () -> Unit,
    onOpenAppearanceEditor: () -> Unit,
    onNavigateRoute: (String) -> Unit
) {
    val palette = LocalLacLacColors.current
    val categories = listOf(
        "Nổi bật",
        "Tất cả",
        "Yêu thích",
        "Robot",
        "Anime",
        "Fantasy",
        "Cyberpunk",
        "Động vật",
        "Thiên nhiên",
        "Giọng nói",
        "Âm thanh",
        "Tính cách",
        "Theo mùa"
    )
    var selectedCategory by remember { mutableStateOf("Nổi bật") }
    var searchQuery by remember { mutableStateOf("") }
    var previewPreset by remember(faceCustomization.themeId) {
        mutableStateOf(EyeThemeCatalog.findById(faceCustomization.themeId))
    }

    val libraryItems = remember { buildPersonalLibraryCatalog() }

    val filteredItems = remember(libraryItems, selectedCategory, searchQuery, favoriteEyeIds) {
        libraryItems.filter { item ->
            val qOk = searchQuery.isBlank() ||
                item.titleVi.contains(searchQuery, true) ||
                item.descriptionVi.contains(searchQuery, true) ||
                item.category.contains(searchQuery, true)
            val catOk = when (selectedCategory) {
                "Tất cả" -> true
                "Yêu thích" -> item.eyePresetId != null && item.eyePresetId in favoriteEyeIds
                "Nổi bật" -> item.id in setOf(
                    "col_core", "col_anime", "col_fantasy", "col_cyber", "col_galaxy",
                    "cute_baby", "emo_robot", "voice_pack_vi", "persona_pack"
                )
                else -> item.category.equals(selectedCategory, ignoreCase = true)
            }
            qOk && catOk
        }
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            VmcTopBar(
                title = "Thư viện giao diện",
                subtitle = "Mở khóa sẵn 30 kiểu mắt & bộ sưu tập cá nhân",
                actions = {
                    OutlinedButton(
                        onClick = onOpenAppearanceEditor,
                        modifier = Modifier.padding(end = 8.dp).testTag("library_open_editor_button")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Chỉnh sâu")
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Preview Stage
            item {
                Card(
                    shape = RoundedCornerShape(LacLacRadius.xl),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF000000)),
                    border = BorderStroke(1.dp, previewPreset.primaryColor.copy(alpha = 0.42f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = previewPreset.nameVi,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFFF5F7FA),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = previewPreset.subtitleVi,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF9298A3),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPill(
                                label = if (faceCustomization.themeId == previewPreset.id) "Đang áp dụng" else "Xem trước",
                                color = previewPreset.primaryColor
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                        ) {
                            LivingRobotCanvas(
                                mood = RobotMood.HAPPY,
                                pose = pose,
                                customization = faceCustomization.copy(
                                    themeId = previewPreset.id,
                                    customEyeColorHex = null,
                                    rightEyeColorHex = null,
                                    mouthStyle = previewPreset.defaultMouth,
                                    particleStyle = previewPreset.defaultParticles
                                ),
                                robotName = robotName,
                                interactive = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    onApplyEyeTheme(
                                        faceCustomization.copy(
                                            themeId = previewPreset.id,
                                            customEyeColorHex = null,
                                            rightEyeColorHex = null,
                                            mouthStyle = previewPreset.defaultMouth,
                                            particleStyle = previewPreset.defaultParticles
                                        )
                                    )
                                },
                                modifier = Modifier.weight(1f).testTag("library_apply_preview_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Text("Áp dụng kiểu mắt này")
                            }
                            OutlinedButton(onClick = onOpenEyeGallery) {
                                Text("Xem lưới 30 mắt")
                            }
                        }
                    }
                }
            }

            // Search
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("Tìm kiếm kiểu mắt, bộ sưu tập, hiệu ứng...") },
                    singleLine = true,
                    shape = RoundedCornerShape(LacLacRadius.md),
                    modifier = Modifier.fillMaxWidth().testTag("library_search_input")
                )
            }

            // Category Pills
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        val selected = selectedCategory == cat
                        Surface(
                            shape = RoundedCornerShape(LacLacRadius.pill),
                            color = if (selected) palette.accent.copy(alpha = 0.16f) else palette.surface,
                            border = BorderStroke(1.dp, if (selected) palette.accent else palette.divider),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { selectedCategory = cat }
                                .testTag("library_cat_$cat")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                Text(
                                    text = cat,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) palette.accent else palette.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                item {
                    LacLacEmptyState(
                        icon = Icons.Default.Palette,
                        title = "Không có mục phù hợp",
                        description = "Thử từ khóa khác hoặc chọn Tất cả để xem toàn bộ 30 kiểu mắt đã mở khóa sẵn.",
                        actionLabel = "Xem Tất cả",
                        onAction = {
                            searchQuery = ""
                            selectedCategory = "Tất cả"
                        }
                    )
                }
            }

            items(filteredItems, key = { it.id }) { item ->
                val eyePreset = item.eyePresetId?.let { EyeThemeCatalog.findById(it) }
                    ?: item.pack?.eyeIds?.firstOrNull()?.let { EyeThemeCatalog.findById(it) }
                val isCurrentlyApplied = eyePreset != null && faceCustomization.themeId == eyePreset.id && item.pack == null
                val isFavorite = item.eyePresetId != null && item.eyePresetId in favoriteEyeIds

                ObsidianCard(
                    highlightColor = if (isCurrentlyApplied) palette.accent else null
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(item.category, if (item.pack != null) PlasmaViolet else NeonMint)
                            StatusPill("Mở khóa sẵn", EmeraldSuccess)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = item.compatibilityVi,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                            if (item.eyePresetId != null) {
                                IconButton(onClick = { onToggleFavorite(item.eyePresetId) }) {
                                    Icon(
                                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = "Yêu thích",
                                        tint = if (isFavorite) Color(0xFFFF5C8D) else palette.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (eyePreset != null) {
                            Surface(
                                shape = RoundedCornerShape(LacLacRadius.md),
                                color = Color(0xFF000000),
                                border = BorderStroke(1.dp, eyePreset.primaryColor.copy(alpha = 0.45f)),
                                modifier = Modifier.size(width = 104.dp, height = 64.dp)
                            ) {
                                LivingRobotCanvas(
                                    mood = item.previewMood,
                                    pose = RobotFacePose(),
                                    customization = FaceCustomization(
                                        themeId = eyePreset.id,
                                        mouthStyle = eyePreset.defaultMouth,
                                        particleStyle = eyePreset.defaultParticles,
                                        showSoundWave = false
                                    ),
                                    robotName = robotName,
                                    interactive = false,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(LacLacRadius.md),
                                color = palette.surfaceElevated,
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = when (item.category) {
                                            "Giọng nói", "Âm thanh" -> Icons.Default.SettingsVoice
                                            "Tính cách" -> Icons.Default.Psychology
                                            else -> Icons.Default.AutoAwesome
                                        },
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.titleVi, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text(item.descriptionVi, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item.effectTags.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(LacLacRadius.sm),
                                color = palette.surfaceElevated
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (eyePreset != null) {
                            OutlinedButton(
                                onClick = { previewPreset = eyePreset },
                                modifier = Modifier.weight(1f).testTag("library_try_${item.id}")
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Xem thử")
                            }
                        }

                        if (item.targetRouteOnApply != null) {
                            Button(
                                onClick = { onNavigateRoute(item.targetRouteOnApply) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Text("Mở thiết lập")
                            }
                        } else if (eyePreset != null) {
                            Button(
                                onClick = {
                                    onApplyEyeTheme(
                                        faceCustomization.copy(
                                            themeId = eyePreset.id,
                                            customEyeColorHex = null,
                                            rightEyeColorHex = null,
                                            mouthStyle = eyePreset.defaultMouth,
                                            particleStyle = eyePreset.defaultParticles
                                        )
                                    )
                                },
                                modifier = Modifier.weight(1f).testTag("library_apply_${item.id}"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isCurrentlyApplied) EmeraldSuccess else palette.accent,
                                    contentColor = palette.onAccent
                                )
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isCurrentlyApplied) "Đang dùng" else "Áp dụng ngay")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildPersonalLibraryCatalog(): List<LibraryItem> {
    val collections = listOf(
        ThemeCollectionPack(
            id = "col_core",
            titleVi = "Bộ Cốt Lõi Lạc Lạc",
            category = "Robot",
            descriptionVi = "Mắt robot cổ điển, EMO, em bé đáng yêu, OLED tối giản và pixel retro tiết kiệm pin.",
            eyeIds = listOf("robot_classic", "emo_robot", "cute_baby", "oled_minimal", "pixel_retro", "sleepy_zzz", "cartoon_3d", "custom_gear")
        ),
        ThemeCollectionPack(
            id = "col_anime",
            titleVi = "Bộ Sưu Tập Anime & Kawaii",
            category = "Anime",
            descriptionVi = "Mắt anime long lanh, kawaii má hồng, mắt trái tim và tinh tú lấp lánh.",
            eyeIds = listOf("anime_sparkle", "kawaii_blush", "heart_cute", "star_orbit")
        ),
        ThemeCollectionPack(
            id = "col_fantasy",
            titleVi = "Bộ Sưu Tập Fantasy & Phép Thuật",
            category = "Fantasy",
            descriptionVi = "Vòng tròn phù thủy, rồng thần, ma thuật cổ ngữ, thiên thần và lửa thiêng.",
            eyeIds = listOf("witch_rune", "dragon_ember", "magic_fantasy", "angel_halo", "sacred_flame", "cute_monster")
        ),
        ThemeCollectionPack(
            id = "col_cyber",
            titleVi = "Bộ Sưu Tập Cyberpunk & Sci-Fi",
            category = "Cyberpunk",
            descriptionVi = "Tâm ngắm HUD đa lớp, hologram 3D, neon đô thị, AI tương lai và kính chắn chiến thuật.",
            eyeIds = listOf("cyberpunk_hud", "hologram_3d", "urban_neon", "future_ai", "cool_visor")
        ),
        ThemeCollectionPack(
            id = "col_galaxy",
            titleVi = "Bộ Sưu Tập Vũ Trụ & Thiên Nhiên",
            category = "Thiên nhiên",
            descriptionVi = "Tinh vân thiên hà, bão sét năng lượng, tinh thể băng giá, mắt mèo và người ngoài hành tinh.",
            eyeIds = listOf("galaxy_cosmos", "lightning_storm", "frost_ice", "energy_wave", "cat_slit", "alien_glow", "human_real")
        )
    ).map { pack ->
        LibraryItem(
            id = pack.id,
            titleVi = pack.titleVi,
            category = pack.category,
            descriptionVi = pack.descriptionVi,
            compatibilityVi = "Z Flip 5 AMOLED",
            effectTags = listOf("${pack.eyeIds.size} kiểu mắt", "60 FPS", "Flex Window"),
            pack = pack
        )
    }

    val eyeCatalogItems = EyeThemeCatalog.presets.map { preset ->
        val cat = when (preset.shapeStyle) {
            EyeShapeStyle.ROBOT_CLASSIC, EyeShapeStyle.EMO_ROBOT, EyeShapeStyle.OLED_MINIMAL,
            EyeShapeStyle.PIXEL_RETRO, EyeShapeStyle.CARTOON_3D, EyeShapeStyle.CUSTOM_GEAR -> "Robot"
            EyeShapeStyle.ANIME_SPARKLE, EyeShapeStyle.CUTE_BABY, EyeShapeStyle.KAWAII_BLUSH,
            EyeShapeStyle.HEART_CUTE, EyeShapeStyle.STAR_ORBIT -> "Anime"
            EyeShapeStyle.WITCH_RUNE, EyeShapeStyle.DRAGON_EMBER, EyeShapeStyle.MAGIC_FANTASY,
            EyeShapeStyle.ANGEL_HALO, EyeShapeStyle.SACRED_FLAME, EyeShapeStyle.CUTE_MONSTER -> "Fantasy"
            EyeShapeStyle.CYBERPUNK_HUD, EyeShapeStyle.HOLOGRAM_3D, EyeShapeStyle.URBAN_NEON,
            EyeShapeStyle.FUTURE_AI, EyeShapeStyle.COOL_VISOR -> "Cyberpunk"
            EyeShapeStyle.CAT_SLIT, EyeShapeStyle.ALIEN_GLOW, EyeShapeStyle.HUMAN_REAL -> "Động vật"
            else -> "Thiên nhiên"
        }
        LibraryItem(
            id = preset.id,
            titleVi = preset.nameVi,
            category = cat,
            descriptionVi = preset.subtitleVi,
            compatibilityVi = "Flex Window OK",
            effectTags = listOf(preset.defaultMouth.displayNameVi, preset.defaultParticles.displayNameVi),
            eyePresetId = preset.id,
            previewMood = if (preset.shapeStyle == EyeShapeStyle.SLEEPY_ZZZ) RobotMood.SLEEPING else RobotMood.HAPPY
        )
    }

    val studioItems = listOf(
        LibraryItem(
            id = "voice_pack_vi",
            titleVi = "Voice Studio Tiếng Việt",
            category = "Giọng nói",
            descriptionVi = "Tinh chỉnh tốc độ, cao độ, âm lượng và chọn trực tiếp giọng TTS cài trên máy.",
            compatibilityVi = "Android TTS",
            effectTags = listOf("Tốc độ", "Cao độ", "Barge-in"),
            targetRouteOnApply = VmcRoutes.VOICE_SETTINGS
        ),
        LibraryItem(
            id = "sound_pack_ambient",
            titleVi = "Cấu hình Âm thanh & Đánh thức",
            category = "Âm thanh",
            descriptionVi = "Khử ồn phần cứng (NS/AEC), độ nhạy câu gọi \"Lạc Lạc ơi\" và ưu tiên Bluetooth.",
            compatibilityVi = "Z Flip 5 Audio",
            effectTags = listOf("NS/AEC", "Bluetooth", "Nghe liên tục"),
            targetRouteOnApply = VmcRoutes.WAKE_SETTINGS
        ),
        LibraryItem(
            id = "persona_pack",
            titleVi = "10 Tính Cách Lạc Lạc AI",
            category = "Tính cách",
            descriptionVi = "Đáng yêu, Tinh nghịch, Dịu dàng, Hài hước, Chuyên nghiệp, Trợ lý công việc, Tri kỷ, Điềm tĩnh, Năng động và Tùy chỉnh.",
            compatibilityVi = "AI Prompt Engine",
            effectTags = listOf("10 Preset", "Xem trước mẫu"),
            targetRouteOnApply = VmcRoutes.PERSONALITY
        ),
        LibraryItem(
            id = "seasonal_tet",
            titleVi = "Sắc Xuân Lấp Lánh",
            category = "Theo mùa",
            descriptionVi = "Ánh vàng rực rỡ và hiệu ứng hạt ấm áp dành cho dịp lễ Tết và kỷ niệm đặc biệt.",
            compatibilityVi = "Z Flip 5 AMOLED",
            effectTags = listOf("Tàn lửa vàng", "Ấm áp", "Lễ hội"),
            eyePresetId = "star_orbit"
        )
    )

    return collections + studioItems + eyeCatalogItems
}
