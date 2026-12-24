package cl.krais.racklens.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import cl.krais.racklens.data.model.AppThemeMode
import cl.krais.racklens.data.model.RackUnitType
import kotlin.math.abs

@Immutable
data class KraisColors(
    val bgApp: Color,
    val bgSurface: Color,
    val bgCard: Color,
    val bgElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val accent: Color,
    val emerald: Color,
    val amber: Color,
    val crimson: Color,
    val slate: Color,
    val isDark: Boolean
)

val DarkNocColors = KraisColors(
    bgApp = Color(0xFF060A12),
    bgSurface = Color(0xFF0D1422),
    bgCard = Color(0xFF111A2B),
    bgElevated = Color(0xFF17243A),
    border = Color(0xFF23324D),
    textPrimary = Color(0xFFF1F5F9),
    textMuted = Color(0xFF94A3B8),
    accent = Color(0xFF38BDF8),
    emerald = Color(0xFF10B981),
    amber = Color(0xFFF59E0B),
    crimson = Color(0xFFEF4444),
    slate = Color(0xFF64748B),
    isDark = true
)

val DaylightColors = KraisColors(
    bgApp = Color(0xFFE9EFF6),
    bgSurface = Color(0xFFFFFFFF),
    bgCard = Color(0xFFF8FAFC),
    bgElevated = Color(0xFFE2E8F0),
    border = Color(0xFFCBD5E1),
    textPrimary = Color(0xFF0F172A),
    textMuted = Color(0xFF475569),
    accent = Color(0xFF0284C7),
    emerald = Color(0xFF059669),
    amber = Color(0xFFD97706),
    crimson = Color(0xFFDC2626),
    slate = Color(0xFF64748B),
    isDark = false
)

val LocalKraisColors = staticCompositionLocalOf { DarkNocColors }

private val MaterialDark = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF04131F),
    secondary = Color(0xFF10B981),
    background = Color(0xFF060A12),
    surface = Color(0xFF0D1422),
    surfaceVariant = Color(0xFF17243A),
    onBackground = Color(0xFFF1F5F9),
    onSurface = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF23324D),
    error = Color(0xFFEF4444)
)

private val MaterialDaylight = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    secondary = Color(0xFF059669),
    background = Color(0xFFE9EFF6),
    surface = Color.White,
    surfaceVariant = Color(0xFFF1F5F9),
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626)
)

@Composable
fun KraisTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val kraisColors = if (themeMode == AppThemeMode.DAYLIGHT) DaylightColors else DarkNocColors
    val m3Scheme = if (themeMode == AppThemeMode.DAYLIGHT) MaterialDaylight else MaterialDark
    CompositionLocalProvider(LocalKraisColors provides kraisColors) {
        MaterialTheme(
            colorScheme = m3Scheme,
            content = content
        )
    }
}

fun statusColor(status: String): Color = when (status.lowercase()) {
    "active" -> Color(0xFF10B981)
    "trunk" -> Color(0xFFF59E0B)
    "down" -> Color(0xFFEF4444)
    else -> Color(0xFF64748B)
}

fun vlanColor(vlan: String): Color {
    val key = vlan.split(",").firstOrNull()?.trim().orEmpty()
    return when (key) {
        "10" -> Color(0xFF3B82F6)
        "20" -> Color(0xFF8B5CF6)
        "30" -> Color(0xFF06B6D4)
        "40" -> Color(0xFFF59E0B)
        "50" -> Color(0xFFEC4899)
        "99" -> Color(0xFF10B981)
        "0", "" -> Color(0xFF64748B)
        else -> {
            val palette = listOf(
                Color(0xFF3B82F6),
                Color(0xFF8B5CF6),
                Color(0xFF06B6D4),
                Color(0xFFF59E0B),
                Color(0xFFEC4899),
                Color(0xFF10B981),
                Color(0xFFF97316)
            )
            palette[abs(key.hashCode()) % palette.size]
        }
    }
}

fun areaColor(office: String): Color {
    val clean = office.trim().lowercase()
    if (clean.isEmpty()) return Color(0xFF475569)
    val palette = listOf(
        Color(0xFF38BDF8), // Sky
        Color(0xFF10B981), // Emerald
        Color(0xFFF59E0B), // Amber
        Color(0xFFA855F7), // Purple
        Color(0xFFEC4899), // Pink
        Color(0xFF06B6D4), // Cyan
        Color(0xFFF97316), // Orange
        Color(0xFF84CC16)  // Lime
    )
    return palette[abs(clean.hashCode()) % palette.size]
}

fun unitAccentColor(unitType: RackUnitType): Color = when (unitType) {
    RackUnitType.PATCH_PANEL -> Color(0xFF38BDF8)
    RackUnitType.SWITCH -> Color(0xFF10B981)
    RackUnitType.FIREWALL -> Color(0xFFF59E0B)
    RackUnitType.CABLE_ORGANIZER -> Color(0xFF475569)
    RackUnitType.FIBER_ODF -> Color(0xFF06B6D4)
    RackUnitType.PDU -> Color(0xFFFB923C)
    RackUnitType.UPS -> Color(0xFF22C55E)
    RackUnitType.NVR_SERVER -> Color(0xFFA855F7)
    RackUnitType.BLANK_SPACER -> Color(0xFF334155)
}
