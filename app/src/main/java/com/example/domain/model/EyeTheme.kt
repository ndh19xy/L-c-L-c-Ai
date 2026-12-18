package com.example.domain.model

import androidx.compose.ui.graphics.Color

enum class EyeShapeStyle {
    ROBOT_CLASSIC,
    EMO_ROBOT,
    CUTE_BABY,
    ANIME_SPARKLE,
    CAT_SLIT,
    WITCH_RUNE,
    DRAGON_EMBER,
    CYBERPUNK_HUD,
    ALIEN_GLOW,
    OLED_MINIMAL,
    PIXEL_RETRO,
    HUMAN_REAL,
    HOLOGRAM_3D,
    GALAXY_COSMOS,
    CUTE_MONSTER,
    MAGIC_FANTASY,
    ANGEL_HALO,
    SACRED_FLAME,
    FROST_ICE,
    URBAN_NEON,
    KAWAII_BLUSH,
    SLEEPY_ZZZ,
    CARTOON_3D,
    FUTURE_AI,
    ENERGY_WAVE,
    STAR_ORBIT,
    LIGHTNING_STORM,
    COOL_VISOR,
    HEART_CUTE,
    CUSTOM_GEAR
}

enum class MouthStyle(val displayNameVi: String) {
    ROUNDED_SMILE("Cười thân thiện"),
    WAVE_EQUALIZER("Sóng âm AI"),
    CAT_W("Miệng mèo :3"),
    PIXEL_BAR("Thanh pixel"),
    MINIMAL_LINE("Đường tối giản")
}

enum class ParticleStyle(val displayNameVi: String) {
    NONE("Không hạt"),
    STAR_DUST("Bụi sao"),
    CYBER_SPARKS("Tia dữ liệu"),
    EMBER_GLOW("Tàn lửa"),
    FROST_FLAKES("Tinh thể băng"),
    MAGIC_ORBS("Hạt phép thuật")
}

data class EyeThemePreset(
    val number: Int,
    val id: String,
    val nameVi: String,
    val subtitleVi: String,
    val shapeStyle: EyeShapeStyle,
    val primaryColorHex: Long,
    val secondaryColorHex: Long,
    val backgroundColorHex: Long,
    val defaultMouth: MouthStyle,
    val defaultParticles: ParticleStyle,
    val glowStrength: Float,
    val animationCadence: Float
) {
    val primaryColor: Color get() = Color(primaryColorHex)
    val secondaryColor: Color get() = Color(secondaryColorHex)
    val backgroundColor: Color get() = Color(backgroundColorHex)
}

data class FaceCustomization(
    val themeId: String = "cute_baby",
    val customEyeColorHex: Long? = null,
    val rightEyeColorHex: Long? = null,
    val customBackgroundHex: Long? = null,
    val eyeScale: Float = 1.0f,          // 0.7f..1.35f
    val eyeSpacing: Float = 1.0f,        // 0.7f..1.4f
    val pupilScale: Float = 1.0f,        // 0.6f..1.4f ("Đồng tử")
    val gazeOffsetX: Float = 0f,         // -1.0f..1.0f ("Hướng nhìn X")
    val gazeOffsetY: Float = 0f,         // -1.0f..1.0f ("Hướng nhìn Y")
    val brightness: Float = 0.95f,       // 0.25f..1.0f
    val animationSpeed: Float = 1.0f,    // 0.5f..1.8f
    val blinkSpeed: Float = 1.0f,        // 0.5f..2.0f ("Tốc độ chớp")
    val glowIntensity: Float = 0.85f,    // 0.0f..1.0f
    val mouthStyle: MouthStyle = MouthStyle.ROUNDED_SMILE,
    val showMouth: Boolean = true,
    val showBlush: Boolean = true,
    val showSoundWave: Boolean = true,
    val particleStyle: ParticleStyle = ParticleStyle.STAR_DUST,
    val expressionIntensity: Float = 1.0f
)

data class SavedCustomEyeTheme(
    val id: String,
    val label: String,
    val customization: FaceCustomization
)

object EyeThemeCatalog {
    val presets: List<EyeThemePreset> = listOf(
        EyeThemePreset(1, "robot_classic", "01. Robot Cổ Điển", "Vòm LED pixel cổ điển vui vẻ đặc trưng robot mini", EyeShapeStyle.ROBOT_CLASSIC, 0xFF38BDF8, 0xFF00E5FF, 0xFF000000, MouthStyle.PIXEL_BAR, ParticleStyle.NONE, 0.85f, 1.0f),
        EyeThemePreset(2, "emo_robot", "02. EMO Robot", "Ánh mắt xếch sắc sảo đầy cá tính kiểu robot bàn làm việc", EyeShapeStyle.EMO_ROBOT, 0xFF00E5FF, 0xFF7DD3FC, 0xFF000000, MouthStyle.MINIMAL_LINE, ParticleStyle.NONE, 0.92f, 1.05f),
        EyeThemePreset(3, "cute_baby", "03. Em Bé Đáng Yêu", "Tròn long lanh hai tầng ánh sao kèm má hồng ngọt ngào", EyeShapeStyle.CUTE_BABY, 0xFF60A5FA, 0xFFF472B6, 0xFF02040A, MouthStyle.ROUNDED_SMILE, ParticleStyle.STAR_DUST, 0.9f, 1.0f),
        EyeThemePreset(4, "anime_sparkle", "04. Anime", "Mi cong sắc nét cùng đồng tử tím hồng lấp lánh", EyeShapeStyle.ANIME_SPARKLE, 0xFFC084FC, 0xFFF472B6, 0xFF07030F, MouthStyle.ROUNDED_SMILE, ParticleStyle.STAR_DUST, 0.85f, 1.1f),
        EyeThemePreset(5, "cat_slit", "05. Mắt Mèo", "Con ngươi dọc vàng hổ phách kèm râu mèo tinh nghịch", EyeShapeStyle.CAT_SLIT, 0xFFFACC15, 0xFFFB923C, 0xFF050402, MouthStyle.CAT_W, ParticleStyle.NONE, 0.85f, 1.05f),
        EyeThemePreset(6, "witch_rune", "06. Phù Thủy", "Vòng tròn pháp thuật tím rực với chòm sao ma mị", EyeShapeStyle.WITCH_RUNE, 0xFFC084FC, 0xFFE879F9, 0xFF070212, MouthStyle.CAT_W, ParticleStyle.MAGIC_ORBS, 0.92f, 0.95f),
        EyeThemePreset(7, "dragon_ember", "07. Rồng Thần", "Mắt rồng rực lửa vàng cam đầy uy lực", EyeShapeStyle.DRAGON_EMBER, 0xFFFF5722, 0xFFFFD54F, 0xFF0B0200, MouthStyle.WAVE_EQUALIZER, ParticleStyle.EMBER_GLOW, 0.96f, 1.0f),
        EyeThemePreset(8, "cyberpunk_hud", "08. Cyberpunk", "Tâm ngắm đa lớp xanh neon và hồng cánh sen tương lai", EyeShapeStyle.CYBERPUNK_HUD, 0xFF00F5D4, 0xFFD946EF, 0xFF02040B, MouthStyle.WAVE_EQUALIZER, ParticleStyle.CYBER_SPARKS, 0.95f, 1.2f),
        EyeThemePreset(9, "alien_glow", "09. Người Ngoài Hành Tinh", "Mắt hạnh nhân lục bảo phát quang huyền bí", EyeShapeStyle.ALIEN_GLOW, 0xFF34D399, 0xFF22D3EE, 0xFF010A08, MouthStyle.MINIMAL_LINE, ParticleStyle.MAGIC_ORBS, 0.9f, 0.9f),
        EyeThemePreset(10, "oled_minimal", "10. OLED Tối Giản", "Hai đường cong thanh mảnh tiết kiệm pin tối đa cho AMOLED", EyeShapeStyle.OLED_MINIMAL, 0xFF38BDF8, 0xFF93C5FD, 0xFF000000, MouthStyle.MINIMAL_LINE, ParticleStyle.NONE, 0.55f, 0.9f),
        EyeThemePreset(11, "pixel_retro", "11. Pixel Retro", "Khung LED 8-bit cổ điển với trái tim pixel ở giữa", EyeShapeStyle.PIXEL_RETRO, 0xFF22D3EE, 0xFF67E8F9, 0xFF00080A, MouthStyle.PIXEL_BAR, ParticleStyle.NONE, 0.78f, 1.2f),
        EyeThemePreset(12, "human_real", "12. Mắt Người", "Mống mắt xanh lam sâu thẳm giàu chiều sâu và chân thực", EyeShapeStyle.HUMAN_REAL, 0xFF2563EB, 0xFF93C5FD, 0xFF030712, MouthStyle.ROUNDED_SMILE, ParticleStyle.NONE, 0.65f, 1.0f),
        EyeThemePreset(13, "hologram_3d", "13. Hologram 3D", "Vòng chiếu ba chiều nổi khối với quỹ đạo elip quét", EyeShapeStyle.HOLOGRAM_3D, 0xFF00E5FF, 0xFF818CF8, 0xFF020614, MouthStyle.WAVE_EQUALIZER, ParticleStyle.CYBER_SPARKS, 0.94f, 1.2f),
        EyeThemePreset(14, "galaxy_cosmos", "14. Thiên Hà", "Tinh vân vũ trụ tím xanh lấp lánh hàng chục vì sao", EyeShapeStyle.GALAXY_COSMOS, 0xFF8B5CF6, 0xFF38BDF8, 0xFF02010C, MouthStyle.ROUNDED_SMILE, ParticleStyle.STAR_DUST, 0.95f, 0.88f),
        EyeThemePreset(15, "cute_monster", "15. Quái Vật Cute", "Mắt tròn tím tinh nghịch kèm nụ cười răng nanh nhỏ", EyeShapeStyle.CUTE_MONSTER, 0xFFA855F7, 0xFFE9D5FF, 0xFF07020D, MouthStyle.CAT_W, ParticleStyle.MAGIC_ORBS, 0.88f, 1.15f),
        EyeThemePreset(16, "magic_fantasy", "16. Ma Thuật Fantasy", "Ngôi sao lục giác cổ ngữ xoay chậm phát sáng", EyeShapeStyle.MAGIC_FANTASY, 0xFFD946EF, 0xFFA855F7, 0xFF080212, MouthStyle.WAVE_EQUALIZER, ParticleStyle.MAGIC_ORBS, 0.95f, 1.0f),
        EyeThemePreset(17, "angel_halo", "17. Thiên Thần", "Đôi cánh ánh sáng thiên thanh cùng vòng hào quang vàng", EyeShapeStyle.ANGEL_HALO, 0xFF38BDF8, 0xFFFDE68A, 0xFF030814, MouthStyle.ROUNDED_SMILE, ParticleStyle.STAR_DUST, 0.9f, 0.88f),
        EyeThemePreset(18, "sacred_flame", "18. Lửa Thiêng", "Ngọn lửa thiêng cam vàng bùng cháy theo giọng nói", EyeShapeStyle.SACRED_FLAME, 0xFFFF6D00, 0xFFFFEA00, 0xFF0C0300, MouthStyle.WAVE_EQUALIZER, ParticleStyle.EMBER_GLOW, 1.0f, 1.25f),
        EyeThemePreset(19, "frost_ice", "19. Băng Giá", "Tinh thể băng đa diện xanh ngọc cùng bông tuyết lơ lửng", EyeShapeStyle.FROST_ICE, 0xFF38BDF8, 0xFFE0F2FE, 0xFF020B14, MouthStyle.MINIMAL_LINE, ParticleStyle.FROST_FLAKES, 0.88f, 0.88f),
        EyeThemePreset(20, "urban_neon", "20. Neon Đô Thị", "Khung cyber góc cạnh với dấu X hồng neon nổi loạn", EyeShapeStyle.URBAN_NEON, 0xFFF43F5E, 0xFF22D3EE, 0xFF04020B, MouthStyle.WAVE_EQUALIZER, ParticleStyle.CYBER_SPARKS, 0.95f, 1.2f),
        EyeThemePreset(21, "kawaii_blush", "21. Kawaii", "Đôi mắt híp cười hạnh phúc hồng phấn cùng má ửng đỏ", EyeShapeStyle.KAWAII_BLUSH, 0xFFF472B6, 0xFFFBCFE8, 0xFF09030A, MouthStyle.CAT_W, ParticleStyle.STAR_DUST, 0.85f, 1.05f),
        EyeThemePreset(22, "sleepy_zzz", "22. Buồn Ngủ", "Đôi mắt lim dim mơ màng cùng chữ zZz trôi nhẹ", EyeShapeStyle.SLEEPY_ZZZ, 0xFF60A5FA, 0xFFBAE6FD, 0xFF02040A, MouthStyle.MINIMAL_LINE, ParticleStyle.NONE, 0.7f, 0.7f),
        EyeThemePreset(23, "cartoon_3d", "23. Hoạt Hình", "Mắt tròn 3D sống động ngộ nghĩnh đầy biểu cảm", EyeShapeStyle.CARTOON_3D, 0xFF2563EB, 0xFFFFFFFF, 0xFF050810, MouthStyle.ROUNDED_SMILE, ParticleStyle.NONE, 0.65f, 1.1f),
        EyeThemePreset(24, "future_ai", "24. AI Tương Lai", "Cảm biến quang học đồng tâm chuẩn xác kiểu trí tuệ nhân tạo", EyeShapeStyle.FUTURE_AI, 0xFF00E5FF, 0xFF38BDF8, 0xFF01060D, MouthStyle.WAVE_EQUALIZER, ParticleStyle.CYBER_SPARKS, 0.92f, 1.1f),
        EyeThemePreset(25, "energy_wave", "25. Sóng Năng Lượng", "Sóng âm tần số cao dao động bên trong viền mắt phát sáng", EyeShapeStyle.ENERGY_WAVE, 0xFF38BDF8, 0xFFA855F7, 0xFF02040E, MouthStyle.WAVE_EQUALIZER, ParticleStyle.CYBER_SPARKS, 0.92f, 1.25f),
        EyeThemePreset(26, "star_orbit", "26. Tinh Tú", "Ngôi sao năm cánh rực sáng bên trong quỹ đạo tinh cầu", EyeShapeStyle.STAR_ORBIT, 0xFF00E5FF, 0xFFA855F7, 0xFF03020D, MouthStyle.ROUNDED_SMILE, ParticleStyle.STAR_DUST, 0.92f, 1.0f),
        EyeThemePreset(27, "lightning_storm", "27. Bão Sét", "Tia sét xanh điện giật lóe sáng mạnh mẽ đầy năng lượng", EyeShapeStyle.LIGHTNING_STORM, 0xFF38BDF8, 0xFFE0F2FE, 0xFF020612, MouthStyle.WAVE_EQUALIZER, ParticleStyle.CYBER_SPARKS, 1.0f, 1.3f),
        EyeThemePreset(28, "cool_visor", "28. Ngầu Cool", "Kính chắn đa giác sắc lạnh phong thái chiến binh công nghệ", EyeShapeStyle.COOL_VISOR, 0xFF22D3EE, 0xFF0EA5E9, 0xFF000408, MouthStyle.MINIMAL_LINE, ParticleStyle.NONE, 0.85f, 1.0f),
        EyeThemePreset(29, "heart_cute", "29. Dễ Thương BL", "Đôi mắt hình trái tim hồng rực tỏa nắng cùng má hồng", EyeShapeStyle.HEART_CUTE, 0xFFF472B6, 0xFFFF9ECE, 0xFF0A0208, MouthStyle.ROUNDED_SMILE, ParticleStyle.STAR_DUST, 0.9f, 1.05f),
        EyeThemePreset(30, "custom_gear", "30. Tùy Chỉnh", "Bánh răng cơ khí trong khung ngắm kỹ thuật — tự do biến hóa", EyeShapeStyle.CUSTOM_GEAR, 0xFF22D3EE, 0xFF64FFDA, 0xFF02080A, MouthStyle.WAVE_EQUALIZER, ParticleStyle.CYBER_SPARKS, 0.88f, 1.0f)
    )

    fun findById(id: String): EyeThemePreset =
        presets.firstOrNull { it.id == id } ?: presets.firstOrNull { it.id == "cute_baby" } ?: presets.first()
}
