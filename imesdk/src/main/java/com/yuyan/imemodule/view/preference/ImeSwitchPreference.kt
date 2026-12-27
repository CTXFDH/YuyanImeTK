package com.yuyan.imemodule.view.preference

import android.content.Context
import android.view.ViewGroup
import android.widget.Switch
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import androidx.preference.PreferenceViewHolder
import androidx.preference.SwitchPreferenceCompat
import com.yuyan.imemodule.R
import com.yuyan.imemodule.prefs.restore
import com.yuyan.imemodule.utils.DialogStyleUtils
import com.yuyan.imemodule.utils.applySettingsSwitch

open class ImeSwitchPreference(context: Context) : SwitchPreferenceCompat(context) {
    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.findViewById(android.R.id.widget_frame)?.let { frame ->
            val sw = (frame as? ViewGroup)?.let { group ->
                (0 until group.childCount)
                    .mapNotNull { group.getChildAt(it) as? SwitchCompat }
                    .firstOrNull() ?: (0 until group.childCount)
                    .mapNotNull { group.getChildAt(it) as? Switch }
                    .firstOrNull()
            }
            sw?.let { applySettingsSwitch(it) }
        }
        holder.itemView.setOnLongClickListener {
            val dialog = AlertDialog.Builder(context)
                .setTitle(title ?: "Preference")
                .setMessage(R.string.whether_reset_switch_preference)
                .setNegativeButton(android.R.string.cancel) { _, _ -> }
                .setPositiveButton(R.string.reset) { _, _ -> restore() }
                .show()
            DialogStyleUtils.centerTitle(dialog)
            true
        }
    }
}
