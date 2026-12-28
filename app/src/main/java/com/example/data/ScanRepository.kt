package com.example.data

import kotlinx.coroutines.flow.Flow

class ScanRepository(private val dao: ScanDao) {

    val allRecords: Flow<List<ScanRecordEntity>> = dao.observeAllRecords()
    val checklistItems: Flow<List<ChecklistItemEntity>> = dao.observeChecklist()

    suspend fun saveRecord(record: ScanRecordEntity): Long = dao.insertRecord(record)

    suspend fun insertScan(record: ScanRecordEntity): Long = dao.insertRecord(record)

    suspend fun toggleFavorite(id: Long, current: Boolean) = dao.setFavorite(id, !current)

    suspend fun renameRecord(id: Long, title: String) = dao.updateTitle(id, title.trim())

    suspend fun deleteRecord(id: Long) = dao.deleteById(id)

    suspend fun clearAllRecords() = dao.clearAll()

    suspend fun ensureChecklistSeeded() {
        if (dao.countChecklist() == 0) {
            dao.insertChecklistItems(defaultChecklistItems())
        }
    }

    suspend fun toggleChecklistItem(id: Int, isChecked: Boolean) =
        dao.setChecklistChecked(id, isChecked)

    suspend fun resetChecklist() = dao.resetChecklist()

    private fun defaultChecklistItems(): List<ChecklistItemEntity> = listOf(
        ChecklistItemEntity(
            id = 1,
            zone = "غرفة النوم",
            title = "أجهزة كشف الدخان ومستشعرات السقف",
            tip = "افحص الفتحات الصغيرة غير المتماثلة أو الوميض الأحمر الخافت عند إطفاء الإضاءة."
        ),
        ChecklistItemEntity(
            id = 2,
            zone = "غرفة النوم",
            title = "ساعات المكتب والمنبهات الرقمية",
            tip = "وجّه الكاميرا بفلتر العاكس الأحمر نحو واجهة الساعة الزجاجية بحثًا عن انعكاس عدسة."
        ),
        ChecklistItemEntity(
            id = 3,
            zone = "غرفة النوم",
            title = "شواحن USB والمقابس الكهربائية",
            tip = "انتبه للشواحن الجدارية الموصلة مسبقًا والتي تحتوي ثقبًا دائريًا صغيرًا بالمنتصف."
        ),
        ChecklistItemEntity(
            id = 4,
            zone = "الحمام",
            title = "المرايا (اختبار الإصبع)",
            tip = "ضع إصبعك على المرآة: وجود فجوة يعني مرآة عادية، وتلاصق الصورة مباشرة يستدعي الفحص."
        ),
        ChecklistItemEntity(
            id = 5,
            zone = "الحمام",
            title = "فتحات التهوية والسخانات",
            tip = "استخدم فلتر الأشعة تحت الحمراء مع إطفاء الضوء لرصد أي LED خفي داخل الفتحات."
        ),
        ChecklistItemEntity(
            id = 6,
            zone = "غرفة المعيشة",
            title = "أجهزة التلفاز وصناديق الاستقبال",
            tip = "قرّب كاشف المجال المغناطيسي EMF من الحواف والمنافذ غير المعتادة خلف الجهاز."
        ),
        ChecklistItemEntity(
            id = 7,
            zone = "غرفة المعيشة",
            title = "الديكورات والنباتات واللوحات",
            tip = "تفقّد إطارات الصور وقطع الديكور المواجهة للسرير أو منطقة الجلوس."
        ),
        ChecklistItemEntity(
            id = 8,
            zone = "الشبكة",
            title = "فحص أجهزة الشبكة المحلية Wi-Fi",
            tip = "شغّل فاحص الشبكة المحلية للتحقق من وجود منافذ بث RTSP أو كاميرات IP متصلة."
        )
    )
}
