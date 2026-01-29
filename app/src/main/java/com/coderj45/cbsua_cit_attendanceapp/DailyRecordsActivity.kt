package com.coderj45.cbsua_cit_attendanceapp

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

class DailyRecordsActivity : AppCompatActivity() {

    private lateinit var database: AppDatabase
    private lateinit var adapter: AttendanceAdapter
    private var subject: String = ""
    private var section: String = ""
    private var date: String = ""

    private lateinit var tvTotal: TextView
    private lateinit var tvPresent: TextView
    private lateinit var tvAbsent: TextView
    private lateinit var tvLate: TextView
    private lateinit var tvExcuse: TextView
    private lateinit var tvActiveFilter: TextView

    private var allRecords = mutableListOf<AttendanceEntity>()
    private var currentFilter: String = "ALL"
    private var currentQuery: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_daily_records)

        subject = intent.getStringExtra("SUBJECT") ?: ""
        section = intent.getStringExtra("SECTION") ?: ""
        date = intent.getStringExtra("DATE") ?: ""

        findViewById<MaterialToolbar>(R.id.toolbar)?.setNavigationOnClickListener {
            finish()
        }

        tvTotal = findViewById(R.id.tvTotalCount)
        tvPresent = findViewById(R.id.tvPresentCount)
        tvAbsent = findViewById(R.id.tvAbsentCount)
        tvLate = findViewById(R.id.tvLateCount)
        tvExcuse = findViewById(R.id.tvExcuseCount)
        tvActiveFilter = findViewById(R.id.tvActiveFilter)

        setupFilterListeners()
        setupSearch()

        val inputFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val displayFormat = SimpleDateFormat("MMM. dd, yyyy EEEE", Locale.getDefault())
        val formattedDate = try {
            val dateObj = inputFormat.parse(date)
            if (dateObj != null) displayFormat.format(dateObj) else date
        } catch (e: Exception) {
            date
        }

        findViewById<TextView>(R.id.tvDateHeader).text = formattedDate
        findViewById<TextView>(R.id.tvClassSubHeader).text = "$subject | Section: $section"

        database = AppDatabase.getDatabase(this)
        val rvDailyRecords = findViewById<RecyclerView>(R.id.rvDailyRecords)
        
        adapter = AttendanceAdapter(
            attendanceList = emptyList(),
            onDeleteClick = { record -> showDeleteConfirmation(record) },
            onEditNameClick = { record -> showEditNameDialog(record) },
            onStatusClick = { record -> showStatusToggleDialog(record) },
            onItemClick = { record -> 
                val intent = Intent(this, StudentReportActivity::class.java).apply {
                    putExtra("STUDENT_ID", record.studentId)
                    putExtra("STUDENT_NAME", record.studentName)
                    putExtra("SUBJECT", subject)
                    putExtra("SECTION", section)
                }
                startActivity(intent)
            }
        )
        
        rvDailyRecords.layoutManager = LinearLayoutManager(this)
        rvDailyRecords.adapter = adapter

        loadDailyAttendance()
    }

    private fun setupSearch() {
        val searchView = findViewById<SearchView>(R.id.searchView)
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                return false
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                currentQuery = newText ?: ""
                applyFilterAndSearch()
                return true
            }
        })
    }

    private fun setupFilterListeners() {
        findViewById<MaterialCardView>(R.id.layoutTotal).setOnClickListener {
            currentFilter = "ALL"
            applyFilterAndSearch()
        }
        findViewById<MaterialCardView>(R.id.layoutPresent).setOnClickListener {
            currentFilter = "PRESENT"
            applyFilterAndSearch()
        }
        findViewById<MaterialCardView>(R.id.layoutAbsent).setOnClickListener {
            currentFilter = "ABSENT"
            applyFilterAndSearch()
        }
        findViewById<MaterialCardView>(R.id.layoutLate).setOnClickListener {
            currentFilter = "LATE"
            applyFilterAndSearch()
        }
        findViewById<MaterialCardView>(R.id.layoutExcuse).setOnClickListener {
            currentFilter = "EXCUSED"
            applyFilterAndSearch()
        }
    }

    private fun applyFilterAndSearch() {
        var filteredList = when (currentFilter) {
            "PRESENT" -> allRecords.filter { it.scanTime != "ABSENT" && it.scanTime != "EXCUSED" && !it.scanTime.startsWith("LATE") }
            "ABSENT" -> allRecords.filter { it.scanTime == "ABSENT" }
            "LATE" -> allRecords.filter { it.scanTime.startsWith("LATE") }
            "EXCUSED" -> allRecords.filter { it.scanTime == "EXCUSED" }
            else -> allRecords
        }

        if (currentQuery.isNotEmpty()) {
            filteredList = filteredList.filter { 
                it.studentName?.contains(currentQuery, ignoreCase = true) == true || 
                it.studentId.contains(currentQuery, ignoreCase = true)
            }
        }

        adapter.updateList(filteredList)
        
        tvActiveFilter.text = when(currentFilter) {
            "ALL" -> "Showing: All Students"
            "PRESENT" -> "Showing: Present"
            "ABSENT" -> "Showing: Absent"
            "LATE" -> "Showing: Late"
            "EXCUSED" -> "Showing: Excused"
            else -> "Showing: Filtered"
        }
    }

    private fun loadDailyAttendance() {
        lifecycleScope.launch(Dispatchers.IO) {
            val scannedRecords = database.attendanceDao().getAttendanceByDate(subject, section, date)
            val scannedIds = scannedRecords.map { it.studentId }.toSet()
            val allRegisteredStudents = database.attendanceDao().getAllStudentNames()
            val classHistory = database.attendanceDao().getAttendanceByClass(subject, section)
            val classRosterIds = classHistory.map { it.studentId }.toSet()

            val finalList = mutableListOf<AttendanceEntity>()
            finalList.addAll(scannedRecords)

            allRegisteredStudents.forEach { student ->
                if (classRosterIds.contains(student.studentId) && !scannedIds.contains(student.studentId)) {
                    finalList.add(AttendanceEntity(
                        studentId = student.studentId,
                        studentName = student.name,
                        scanTime = "ABSENT",
                        date = date,
                        subject = subject,
                        section = section
                    ))
                }
            }
            
            allRecords.clear()
            allRecords.addAll(finalList)

            val total = finalList.size
            val late = scannedRecords.count { it.scanTime.startsWith("LATE") }
            val excuse = scannedRecords.count { it.scanTime == "EXCUSED" }
            val present = scannedRecords.size - late - excuse
            val absent = total - scannedRecords.size

            withContext(Dispatchers.Main) {
                applyFilterAndSearch()
                tvTotal.text = total.toString()
                tvPresent.text = present.toString()
                tvAbsent.text = absent.toString()
                tvLate.text = late.toString()
                tvExcuse.text = excuse.toString()
            }
        }
    }

    private fun showStatusToggleDialog(record: AttendanceEntity) {
        val options = arrayOf("Present (P)", "Absent (A)", "Late (L)", "Excused (E)")
        var currentSelection = when {
            record.scanTime == "ABSENT" -> 1
            record.scanTime == "EXCUSED" -> 3
            record.scanTime.startsWith("LATE") -> 2
            else -> 0
        }

        AlertDialog.Builder(this)
            .setTitle("Set Status for ${record.studentName ?: record.studentId}")
            .setSingleChoiceItems(options, currentSelection) { dialog, which ->
                val newStatus = when (which) {
                    0 -> SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(java.util.Date()) // P (Current Time)
                    1 -> "ABSENT" // A
                    2 -> "LATE (${SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(java.util.Date())})" // L
                    3 -> "EXCUSED" // E
                    else -> record.scanTime
                }
                updateAttendanceStatus(record, newStatus)
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateAttendanceStatus(record: AttendanceEntity, status: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            // If it's a virtual "ABSENT" record (not in DB yet), we need to insert it
            // If it's already in DB, update/insert will handle it
            database.attendanceDao().insertAttendance(record.copy(scanTime = status))
            loadDailyAttendance()
        }
    }

    private fun showEditNameDialog(record: AttendanceEntity) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_name, null)
        val etName = dialogView.findViewById<EditText>(R.id.etStudentName)
        etName.setText(record.studentName ?: "")

        AlertDialog.Builder(this)
            .setTitle("Assign Name to ID")
            .setMessage("Student ID: ${record.studentId}")
            .setView(dialogView)
            .setPositiveButton("Save") { _, _ ->
                val newName = etName.text.toString().trim()
                if (newName.isNotEmpty()) {
                    updateName(record.studentId, newName)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateName(studentId: String, name: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            database.attendanceDao().updateStudentName(StudentNameEntity(studentId, name))
            database.attendanceDao().updateAttendanceStudentNames(studentId, name)
            loadDailyAttendance()
            withContext(Dispatchers.Main) {
                Toast.makeText(this@DailyRecordsActivity, "Name updated for ID $studentId", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showDeleteConfirmation(record: AttendanceEntity) {
        AlertDialog.Builder(this)
            .setTitle("Remove Student")
            .setMessage("Remove ${record.studentName ?: record.studentId} from today's list?\n\nNote: If this student was registered, their name will still be in the master list.")
            .setPositiveButton("Remove") { _, _ ->
                deleteRecord(record)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteRecord(record: AttendanceEntity) {
        lifecycleScope.launch(Dispatchers.IO) {
            // Only delete if it's actually in the database
            // Virtual "ABSENT" records don't exist in DB yet
            database.attendanceDao().deleteAttendance(record)
            loadDailyAttendance()
            withContext(Dispatchers.Main) {
                Toast.makeText(this@DailyRecordsActivity, "Record removed", Toast.LENGTH_SHORT).show()
            }
        }
    }
}