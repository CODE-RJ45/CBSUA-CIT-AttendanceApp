package com.coderj45.cbsua_cit_attendanceapp

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var database: AppDatabase
    private lateinit var prefs: SharedPreferences
    private var selectedSubject: String = ""
    private var selectedSection: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        database = AppDatabase.getDatabase(this)
        prefs = getSharedPreferences("AppPrefs", Context.MODE_PRIVATE)

        updateDynamicUI()

        // Action Card Listeners
        findViewById<MaterialCardView>(R.id.btnStartScannerCard).setOnClickListener {
            showClassSelectionDialog()
        }

        findViewById<MaterialCardView>(R.id.btnRegisterClassCard).setOnClickListener {
            startActivity(Intent(this, RegisterClassActivity::class.java))
        }

        findViewById<MaterialCardView>(R.id.btnViewRecordsCard).setOnClickListener {
            startActivity(Intent(this, AttendanceListActivity::class.java))
        }

        findViewById<MaterialCardView>(R.id.btnAboutCard).setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }

        findViewById<ImageButton>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        startCheckingOngoingClasses()
    }

    override fun onResume() {
        super.onResume()
        updateDynamicUI()
    }

    private fun updateDynamicUI() {
        val instructorName = prefs.getString("instructor_name", "Instructor")
        findViewById<TextView>(R.id.tvGreeting).text = "Good Day, $instructorName!"
        findViewById<TextView>(R.id.tvLiveDate).text = SimpleDateFormat("EEEE, MMM dd, yyyy", Locale.getDefault()).format(Date())
        findViewById<TextView>(R.id.tvFooter).text = "CBSUA-CIT Attendance App\nInstructor: $instructorName\n© 2026"
    }

    private fun startCheckingOngoingClasses() {
        lifecycleScope.launch(Dispatchers.IO) {
            while (true) {
                if (prefs.getBoolean("show_home_alert", true)) {
                    checkOngoingClass()
                } else {
                    withContext(Dispatchers.Main) {
                        findViewById<MaterialCardView>(R.id.cvOngoingClass).visibility = View.GONE
                    }
                }
                delay(60000)
            }
        }
    }

    private suspend fun checkOngoingClass() {
        val subjects = database.attendanceDao().getAllSubjects()
        val calendar = Calendar.getInstance()
        val currentDay = calendar.get(Calendar.DAY_OF_WEEK).toString()
        val currentHour = calendar.get(Calendar.HOUR_OF_DAY)
        val currentMin = calendar.get(Calendar.MINUTE)

        var foundClass: SubjectEntity? = null
        var minutesToStart = -1
        var isOngoing = false

        for (subject in subjects) {
            val days1 = subject.daysOfWeek?.split(",") ?: emptyList()
            val days2 = subject.daysOfWeek2?.split(",") ?: emptyList()

            if (days1.contains(currentDay) && !subject.startTime.isNullOrEmpty()) {
                val timeData = compareTime(subject.startTime, currentHour, currentMin)
                if (timeData.first) {
                    foundClass = subject
                    minutesToStart = timeData.second
                    isOngoing = timeData.third
                    break
                }
            }
            if (days2.contains(currentDay) && !subject.startTime2.isNullOrEmpty()) {
                val timeData = compareTime(subject.startTime2, currentHour, currentMin)
                if (timeData.first) {
                    foundClass = subject
                    minutesToStart = timeData.second
                    isOngoing = timeData.third
                    break
                }
            }
        }

        withContext(Dispatchers.Main) {
            updateNotificationUI(foundClass, minutesToStart, isOngoing)
        }
    }

    private fun compareTime(startTimeStr: String, currentHour: Int, currentMin: Int): Triple<Boolean, Int, Boolean> {
        return try {
            val parts = startTimeStr.split(":")
            val startHour = parts[0].toInt()
            val startMin = parts[1].toInt()

            val startTotalMin = startHour * 60 + startMin
            val currentTotalMin = currentHour * 60 + currentMin
            val diff = startTotalMin - currentTotalMin

            when {
                diff in 0..10 -> Triple(true, diff, false)
                diff in -60..-1 -> Triple(true, diff, true)
                else -> Triple(false, 0, false)
            }
        } catch (e: Exception) {
            Triple(false, 0, false)
        }
    }

    private fun updateNotificationUI(subject: SubjectEntity?, minutesToStart: Int, isOngoing: Boolean) {
        val cvOngoingClass = findViewById<MaterialCardView>(R.id.cvOngoingClass)
        val tvTitle = findViewById<TextView>(R.id.tvNotificationTitle)
        val tvSubject = findViewById<TextView>(R.id.tvNotificationSubject)
        val tvTime = findViewById<TextView>(R.id.tvNotificationTime)

        if (subject != null) {
            cvOngoingClass.visibility = View.VISIBLE
            tvSubject.text = "${subject.subject} - ${subject.section}"
            
            if (isOngoing) {
                tvTitle.text = "Live Class Alert"
                tvTime.text = "Started ${-minutesToStart} minutes ago"
            } else {
                val reminderTime = prefs.getInt("reminder_time", 10)
                if (minutesToStart <= reminderTime) {
                    tvTitle.text = "Upcoming Class"
                    tvTime.text = "Starts in $minutesToStart minutes"
                } else {
                    cvOngoingClass.visibility = View.GONE
                }
            }

            cvOngoingClass.setOnClickListener {
                val intent = Intent(this, ScannerActivity::class.java).apply {
                    putExtra("SUBJECT", subject.subject)
                    putExtra("SECTION", subject.section)
                }
                startActivity(intent)
            }
        } else {
            cvOngoingClass.visibility = View.GONE
        }
    }

    private fun showClassSelectionDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_subject_section, null)
        val actvClasses = dialogView.findViewById<AutoCompleteTextView>(R.id.actvClasses)
        val llNoClass = dialogView.findViewById<LinearLayout>(R.id.llNoClassContainer)
        val btnGoToRegister = dialogView.findViewById<Button>(R.id.btnGoToRegister)

        selectedSubject = ""
        selectedSection = ""

        lifecycleScope.launch(Dispatchers.IO) {
            val registeredClasses = database.attendanceDao().getAllSubjects()
            val classStrings = registeredClasses.map { "${it.subject} - ${it.section}" }

            withContext(Dispatchers.Main) {
                if (classStrings.isEmpty()) {
                    llNoClass.visibility = View.VISIBLE
                    actvClasses.isEnabled = false
                } else {
                    llNoClass.visibility = View.GONE
                    actvClasses.isEnabled = true
                    val adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_dropdown_item_1line, classStrings)
                    actvClasses.setAdapter(adapter)

                    actvClasses.setOnItemClickListener { _, _, position, _ ->
                        val selected = registeredClasses[position]
                        selectedSubject = selected.subject
                        selectedSection = selected.section
                    }
                }

                val dialog = AlertDialog.Builder(this@MainActivity)
                    .setTitle("Class Information")
                    .setView(dialogView)
                    .setPositiveButton("Proceed", null)
                    .setNegativeButton("Cancel", null)
                    .create()

                dialog.show()

                btnGoToRegister.setOnClickListener {
                    dialog.dismiss()
                    startActivity(Intent(this@MainActivity, RegisterClassActivity::class.java))
                }

                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    if (selectedSubject.isNotEmpty() && selectedSection.isNotEmpty()) {
                        val intent = Intent(this@MainActivity, ScannerActivity::class.java).apply {
                            putExtra("SUBJECT", selectedSubject)
                            putExtra("SECTION", selectedSection)
                        }
                        startActivity(intent)
                        dialog.dismiss()
                    } else {
                        Toast.makeText(this@MainActivity, "Please select a class from the list", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}