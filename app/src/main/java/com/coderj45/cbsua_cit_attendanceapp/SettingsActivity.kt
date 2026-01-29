package com.coderj45.cbsua_cit_attendanceapp

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var etInstructorName: EditText
    private lateinit var etDepartment: EditText
    private lateinit var etLateThreshold: EditText
    private lateinit var etGracePeriod: EditText
    private lateinit var etScanDelay: EditText
    private lateinit var etReminderTime: EditText
    private lateinit var swBeep: SwitchMaterial
    private lateinit var swVibration: SwitchMaterial
    private lateinit var swHomeAlert: SwitchMaterial
    private lateinit var swTrackLate: SwitchMaterial
    private lateinit var llLateSettings: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        prefs = getSharedPreferences("AppPrefs", Context.MODE_PRIVATE)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        // Initialize Views
        etInstructorName = findViewById(R.id.etInstructorName)
        etDepartment = findViewById(R.id.etDepartment)
        etLateThreshold = findViewById(R.id.etLateThreshold)
        etGracePeriod = findViewById(R.id.etGracePeriod)
        etScanDelay = findViewById(R.id.etScanDelay)
        etReminderTime = findViewById(R.id.etReminderTime)
        swBeep = findViewById(R.id.swBeep)
        swVibration = findViewById(R.id.swVibration)
        swHomeAlert = findViewById(R.id.swHomeAlert)
        swTrackLate = findViewById(R.id.swTrackLate)
        llLateSettings = findViewById(R.id.llLateSettings)

        val btnSave = findViewById<MaterialButton>(R.id.btnSaveSettings)
        val btnClearData = findViewById<MaterialButton>(R.id.btnClearData)

        // Toggle Late Settings Visibility
        swTrackLate.setOnCheckedChangeListener { _, isChecked ->
            llLateSettings.visibility = if (isChecked) View.VISIBLE else View.GONE
        }

        // Load existing settings
        loadSettings()

        btnSave.setOnClickListener {
            saveSettings()
        }

        btnClearData.setOnClickListener {
            showClearDataConfirmation()
        }
    }

    private fun loadSettings() {
        etInstructorName.setText(prefs.getString("instructor_name", "Instructor"))
        etDepartment.setText(prefs.getString("department", ""))
        
        val isLateTracked = prefs.getBoolean("track_late", true)
        swTrackLate.isChecked = isLateTracked
        llLateSettings.visibility = if (isLateTracked) View.VISIBLE else View.GONE
        
        etLateThreshold.setText(prefs.getInt("default_late_threshold", 15).toString())
        etGracePeriod.setText(prefs.getInt("grace_period", 2).toString())
        etScanDelay.setText(prefs.getLong("scan_delay", 3000L).toString())
        etReminderTime.setText(prefs.getInt("reminder_time", 10).toString())
        swBeep.isChecked = prefs.getBoolean("sound_feedback", true)
        swVibration.isChecked = prefs.getBoolean("vibration_feedback", true)
        swHomeAlert.isChecked = prefs.getBoolean("show_home_alert", true)
    }

    private fun saveSettings() {
        val name = etInstructorName.text.toString().trim()
        val dept = etDepartment.text.toString().trim()
        val late = etLateThreshold.text.toString().toIntOrNull() ?: 15
        val grace = etGracePeriod.text.toString().toIntOrNull() ?: 2
        val delay = etScanDelay.text.toString().toLongOrNull() ?: 3000L
        val reminder = etReminderTime.text.toString().toIntOrNull() ?: 10

        prefs.edit().apply {
            putString("instructor_name", name)
            putString("department", dept)
            putBoolean("track_late", swTrackLate.isChecked)
            putInt("default_late_threshold", late)
            putInt("grace_period", grace)
            putLong("scan_delay", delay)
            putInt("reminder_time", reminder)
            putBoolean("sound_feedback", swBeep.isChecked)
            putBoolean("vibration_feedback", swVibration.isChecked)
            putBoolean("show_home_alert", swHomeAlert.isChecked)
            apply()
        }

        Toast.makeText(this, "Settings Saved Successfully!", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun showClearDataConfirmation() {
        AlertDialog.Builder(this)
            .setTitle("Clear All Records?")
            .setMessage("This will permanently delete ALL attendance records for all subjects. This cannot be undone.")
            .setPositiveButton("Delete Everything") { _, _ ->
                clearAllData()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun clearAllData() {
        lifecycleScope.launch(Dispatchers.IO) {
            val database = AppDatabase.getDatabase(this@SettingsActivity)
            database.clearAllTables()
            withContext(Dispatchers.Main) {
                Toast.makeText(this@SettingsActivity, "All data has been cleared.", Toast.LENGTH_LONG).show()
            }
        }
    }
}