package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

object RecordType {
    const val QR = "QR"
    const val BARCODE = "BARCODE"
    const val DOCUMENT = "DOCUMENT"
    const val SNAPSHOT = "SNAPSHOT"
}

@Entity(tableName = "scan_records")
data class ScanRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val formatLabel: String,
    val categoryLabel: String,
    val title: String,
    val content: String,
    val imagePaths: String = "", // semicolon-separated private paths for documents
    val pdfPath: String = "",
    val pageCount: Int = 1,
    val filterUsed: String = "",
    val isFavorite: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
) {
    val pageList: List<String>
        get() = if (imagePaths.isBlank()) emptyList() else imagePaths.split(";").filter { it.isNotBlank() }
}

@Entity(tableName = "checklist_items")
data class ChecklistItemEntity(
    @PrimaryKey val id: Int,
    val zone: String,
    val title: String,
    val tip: String,
    val isChecked: Boolean = false
)
