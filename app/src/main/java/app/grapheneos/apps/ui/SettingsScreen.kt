package app.grapheneos.apps.ui

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import app.grapheneos.apps.R
import app.grapheneos.apps.databinding.SettingsScreenBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch

class SettingsScreen : Fragment() {

    private var _binding: SettingsScreenBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: SharedPreferences
    private var suppressSwitchCallbacks = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = SettingsScreenBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupSlideTransitions(this)
        prefs = requireContext().getSharedPreferences(
            getString(R.string.pref_file_settings),
            Context.MODE_PRIVATE,
        )
        bindUi()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun bindUi() {
        val b = binding

        fun bindSwitch(switch: MaterialSwitch, row: View, keyRes: Int, onChanged: () -> Unit) {
            switch.setOnCheckedChangeListener { _, isChecked ->
                if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
                prefs.edit().putBoolean(key(keyRes), isChecked).apply()
                onChanged()
            }
            row.setOnClickListener {
                if (!switch.isEnabled) return@setOnClickListener
                switch.toggle()
            }
        }

        bindSwitch(b.switchBackgroundCheck, b.rowBackgroundCheck, R.string.pref_key_background_update_check) { render() }
        bindSwitch(b.switchAutoUpdate, b.rowAutoUpdate, R.string.pref_key_auto_update_packages) { }
        bindSwitch(b.switchNocodeUpdates, b.rowNocodeUpdates, R.string.pref_key_always_allow_nocode_updates) { render() }
        bindSwitch(b.switchDynamicColor, b.rowDynamicColor, R.string.pref_key_use_dynamic_color) {
            render()
            android.widget.Toast.makeText(requireContext(), R.string.pref_use_dynamic_color_restart, android.widget.Toast.LENGTH_SHORT).show()
        }

        b.rowCheckInterval.setOnClickListener { showIntervalDialog() }
        b.rowNetworkType.setOnClickListener { showNetworkTypeDialog() }

        render()
    }

    private fun render() {
        val b = binding
        val bgEnabled = prefs.getBoolean(
            key(R.string.pref_key_background_update_check),
            resources.getBoolean(R.bool.pref_def_background_update_check),
        )
        val autoUpdate = prefs.getBoolean(
            key(R.string.pref_key_auto_update_packages),
            resources.getBoolean(R.bool.pref_def_auto_update_packages),
        )
        val nocode = prefs.getBoolean(
            key(R.string.pref_key_always_allow_nocode_updates),
            resources.getBoolean(R.bool.pref_def_always_allow_noCode_updates),
        )
        val dynamicColor = prefs.getBoolean(
            key(R.string.pref_key_use_dynamic_color),
            resources.getBoolean(R.bool.pref_def_use_dynamic_color),
        )

        suppressSwitchCallbacks = true
        b.switchBackgroundCheck.isChecked = bgEnabled
        b.switchAutoUpdate.isChecked = autoUpdate
        b.switchNocodeUpdates.isChecked = nocode
        b.switchDynamicColor.isChecked = dynamicColor
        suppressSwitchCallbacks = false

        b.summaryBackgroundCheck.setText(
            if (bgEnabled) R.string.pref_background_update_check_summary_on
            else R.string.pref_background_update_check_summary_off
        )
        b.summaryNocodeUpdates.setText(
            if (nocode) R.string.pref_always_allow_noCode_updates_summary_on
            else R.string.pref_always_allow_noCode_updates_summary_off
        )

        b.summaryDynamicColor.setText(
            if (dynamicColor) R.string.pref_use_dynamic_color_summary_on
            else R.string.pref_use_dynamic_color_summary_off
        )

        b.valueCheckInterval.text = currentIntervalLabel()
        b.valueNetworkType.text = currentNetworkTypeLabel()

        setRowEnabled(b.rowCheckInterval, b.titleCheckInterval, b.valueCheckInterval, bgEnabled)
        setRowEnabled(b.rowAutoUpdate, b.titleAutoUpdate, null, bgEnabled)
        b.switchAutoUpdate.isEnabled = bgEnabled
        b.rowAutoUpdate.isClickable = bgEnabled
        setRowEnabled(b.rowNetworkType, b.titleNetworkType, b.valueNetworkType, bgEnabled)
    }

    private fun setRowEnabled(row: View, title: View, subtitle: View?, enabled: Boolean) {
        row.isEnabled = enabled
        row.isClickable = enabled
        row.alpha = if (enabled) 1f else 0.45f
        title.alpha = if (enabled) 1f else 0.45f
        subtitle?.alpha = if (enabled) 1f else 0.45f
    }

    private fun showIntervalDialog() {
        if (!binding.rowCheckInterval.isEnabled) return
        val values = resources.getStringArray(R.array.pref_values_background_update_check_interval)
        val labels = resources.getStringArray(R.array.pref_labels_entries_background_update_check_interval)
        val current = prefs.getString(
            key(R.string.pref_key_background_update_check_interval),
            getString(R.string.pref_def_background_update_check_interval),
        )
        val checked = values.indexOf(current).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.pref_background_update_check_interval)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                prefs.edit().putString(key(R.string.pref_key_background_update_check_interval), values[which]).apply()
                binding.valueCheckInterval.text = labels[which]
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showNetworkTypeDialog() {
        if (!binding.rowNetworkType.isEnabled) return
        val values = resources.getStringArray(R.array.pref_values_network_type_for_auto_update_job)
        val labels = resources.getStringArray(R.array.pref_labels_network_type_for_auto_updates)
        val current = prefs.getString(
            key(R.string.pref_key_network_type_for_auto_update_job),
            getString(R.string.pref_def_network_type_for_bg_update_job),
        )
        val checked = values.indexOf(current).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.pref_network_type_for_auto_updates)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                prefs.edit().putString(key(R.string.pref_key_network_type_for_auto_update_job), values[which]).apply()
                binding.valueNetworkType.text = labels[which]
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun currentIntervalLabel(): String {
        val values = resources.getStringArray(R.array.pref_values_background_update_check_interval)
        val labels = resources.getStringArray(R.array.pref_labels_entries_background_update_check_interval)
        val current = prefs.getString(
            key(R.string.pref_key_background_update_check_interval),
            getString(R.string.pref_def_background_update_check_interval),
        )
        val idx = values.indexOf(current)
        return if (idx >= 0) labels[idx] else labels.getOrElse(2) { values.getOrElse(0) { "" } }
    }

    private fun currentNetworkTypeLabel(): String {
        val values = resources.getStringArray(R.array.pref_values_network_type_for_auto_update_job)
        val labels = resources.getStringArray(R.array.pref_labels_network_type_for_auto_updates)
        val current = prefs.getString(
            key(R.string.pref_key_network_type_for_auto_update_job),
            getString(R.string.pref_def_network_type_for_bg_update_job),
        )
        val idx = values.indexOf(current)
        return if (idx >= 0) labels[idx] else labels.getOrElse(0) { "" }
    }

    private fun key(resId: Int): String = getString(resId)
}
