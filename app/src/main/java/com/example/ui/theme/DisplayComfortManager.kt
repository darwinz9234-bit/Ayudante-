package com.example.ui.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.displayComfortDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vozlibro_display_comfort"
)

data class DisplayComfortState(
    val hdVisionEnabled: Boolean = true,
    val eyeCareFilterEnabled: Boolean = true,
    val warmthLevel: Float = 0.25f,
    val antiGlareLevel: Float = 0.08f
)

object DisplayComfortHelper {
    fun clampWarmth(value: Float): Float = value.coerceIn(0f, 1f)
    fun clampAntiGlare(value: Float): Float = value.coerceIn(0f, 1f)

    /**
     * Converts user-facing 0..1 warmth into a gentle amber tint alpha (max 0.18f)
     * so blue light is softened while keeping text sharp and high-contrast.
     */
    fun warmFilterAlpha(enabled: Boolean, warmthLevel: Float): Float {
        if (!enabled) return 0f
        return clampWarmth(warmthLevel) * 0.18f
    }

    /**
     * Converts user-facing 0..1 anti-glare slider into subtle soft attenuation (max 0.28f)
     * to prevent harsh glare in low-light rooms without obscuring content.
     */
    fun antiGlareAlpha(enabled: Boolean, antiGlareLevel: Float): Float {
        if (!enabled) return 0f
        return clampAntiGlare(antiGlareLevel) * 0.28f
    }
}

object DisplayComfortManager {
    private val KEY_HD_VISION = booleanPreferencesKey("hd_vision_enabled")
    private val KEY_EYE_CARE = booleanPreferencesKey("eye_care_filter_enabled")
    private val KEY_WARMTH = floatPreferencesKey("eye_care_warmth")
    private val KEY_ANTI_GLARE = floatPreferencesKey("eye_care_anti_glare")

    fun observe(context: Context): Flow<DisplayComfortState> {
        return context.applicationContext.displayComfortDataStore.data.map { prefs ->
            DisplayComfortState(
                hdVisionEnabled = prefs[KEY_HD_VISION] ?: true,
                eyeCareFilterEnabled = prefs[KEY_EYE_CARE] ?: true,
                warmthLevel = DisplayComfortHelper.clampWarmth(prefs[KEY_WARMTH] ?: 0.25f),
                antiGlareLevel = DisplayComfortHelper.clampAntiGlare(prefs[KEY_ANTI_GLARE] ?: 0.08f)
            )
        }
    }

    suspend fun setHdVisionEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.displayComfortDataStore.edit { prefs ->
            prefs[KEY_HD_VISION] = enabled
        }
    }

    suspend fun setEyeCareFilterEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.displayComfortDataStore.edit { prefs ->
            prefs[KEY_EYE_CARE] = enabled
        }
    }

    suspend fun setWarmthLevel(context: Context, level: Float) {
        context.applicationContext.displayComfortDataStore.edit { prefs ->
            prefs[KEY_WARMTH] = DisplayComfortHelper.clampWarmth(level)
        }
    }

    suspend fun setAntiGlareLevel(context: Context, level: Float) {
        context.applicationContext.displayComfortDataStore.edit { prefs ->
            prefs[KEY_ANTI_GLARE] = DisplayComfortHelper.clampAntiGlare(level)
        }
    }
}
