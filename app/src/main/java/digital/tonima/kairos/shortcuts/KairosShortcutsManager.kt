package digital.tonima.kairos.shortcuts

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import digital.tonima.kairos.MainActivity
import digital.tonima.kairos.core.R

object KairosShortcutsManager {
    const val ACTION_SHORTCUT_CREATE_EVENT = "digital.tonima.kairos.shortcut.CREATE_EVENT"
    const val ACTION_SHORTCUT_TOGGLE_ALARMS = "digital.tonima.kairos.shortcut.TOGGLE_ALARMS"
    const val ACTION_SHORTCUT_PAUSE_24H = "digital.tonima.kairos.shortcut.PAUSE_24H"
    const val ACTION_SHORTCUT_OFFLINE_BRIEFING = "digital.tonima.kairos.shortcut.OFFLINE_BRIEFING"

    fun publish(context: Context) {
        val shortcuts =
            listOf(
                buildShortcut(
                    context = context,
                    id = "shortcut_create_event",
                    action = ACTION_SHORTCUT_CREATE_EVENT,
                    labelRes = R.string.shortcut_create_event,
                    iconRes = R.drawable.ic_k_monochrome,
                ),
                buildShortcut(
                    context = context,
                    id = "shortcut_toggle_alarms",
                    action = ACTION_SHORTCUT_TOGGLE_ALARMS,
                    labelRes = R.string.shortcut_toggle_alarms,
                    iconRes = R.drawable.ic_k_monochrome,
                ),
                buildShortcut(
                    context = context,
                    id = "shortcut_pause_24h",
                    action = ACTION_SHORTCUT_PAUSE_24H,
                    labelRes = R.string.shortcut_pause_24h,
                    iconRes = R.drawable.ic_k_monochrome,
                ),
                buildShortcut(
                    context = context,
                    id = "shortcut_offline_briefing",
                    action = ACTION_SHORTCUT_OFFLINE_BRIEFING,
                    labelRes = R.string.shortcut_offline_briefing,
                    iconRes = R.drawable.ic_k_monochrome,
                ),
            )
        ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
    }

    private fun buildShortcut(
        context: Context,
        id: String,
        action: String,
        labelRes: Int,
        iconRes: Int,
    ): ShortcutInfoCompat {
        val label = context.getString(labelRes)
        val intent =
            Intent(context, MainActivity::class.java).apply {
                this.action = action
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        return ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(IconCompat.createWithResource(context, iconRes))
            .setIntent(intent)
            .build()
    }
}
