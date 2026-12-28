package com.example.core

import com.example.data.RecordType
import com.google.mlkit.vision.barcode.common.Barcode

enum class ParsedContentKind(val labelAr: String) {
    URL("رابط موقع"),
    WIFI("شبكة Wi-Fi"),
    PHONE("رقم هاتف"),
    EMAIL("بريد إلكتروني"),
    SMS("رسالة نصية"),
    GEO("موقع جغرافي"),
    CONTACT("بطاقة تواصل"),
    PRODUCT("باركود منتج"),
    TEXT("نص عادي")
}

data class ParsedBarcode(
    val rawValue: String,
    val recordType: String,
    val formatLabel: String,
    val kind: ParsedContentKind,
    val title: String,
    val details: List<Pair<String, String>>,
    val safetyWarning: String? = null,
    val openableUri: String? = null
)

object BarcodeParser {

    fun parse(barcode: Barcode): ParsedBarcode {
        val raw = barcode.rawValue ?: barcode.displayValue ?: ""
        val format = formatName(barcode.format)
        val recordType = if (barcode.format == Barcode.FORMAT_QR_CODE ||
            barcode.format == Barcode.FORMAT_AZTEC ||
            barcode.format == Barcode.FORMAT_DATA_MATRIX
        ) RecordType.QR else RecordType.BARCODE

        return parseRaw(raw, format, recordType, barcode)
    }

    fun parseRaw(
        raw: String,
        formatLabel: String = "QR",
        recordType: String = RecordType.QR,
        barcode: Barcode? = null
    ): ParsedBarcode {
        val trimmed = raw.trim()
        return when {
            barcode?.valueType == Barcode.TYPE_URL ||
                trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> {
                val url = barcode?.url?.url ?: trimmed
                val warning = analyzeUrlSafety(url)
                val host = runCatching { android.net.Uri.parse(url).host }.getOrNull() ?: url
                ParsedBarcode(
                    rawValue = url,
                    recordType = recordType,
                    formatLabel = formatLabel,
                    kind = ParsedContentKind.URL,
                    title = host,
                    details = listOf("الرابط الكامل" to url),
                    safetyWarning = warning,
                    openableUri = url
                )
            }
            barcode?.valueType == Barcode.TYPE_WIFI ||
                trimmed.startsWith("WIFI:", ignoreCase = true) -> {
                val ssid = barcode?.wifi?.ssid ?: extractWifiField(trimmed, "S") ?: "غير معروف"
                val pass = barcode?.wifi?.password ?: extractWifiField(trimmed, "P") ?: ""
                val enc = when (barcode?.wifi?.encryptionType) {
                    Barcode.WiFi.TYPE_WPA -> "WPA/WPA2"
                    Barcode.WiFi.TYPE_WEP -> "WEP"
                    Barcode.WiFi.TYPE_OPEN -> "مفتوحة (غير مشفّرة)"
                    else -> extractWifiField(trimmed, "T") ?: "غير محدد"
                }
                val details = buildList {
                    add("اسم الشبكة" to ssid)
                    add("نوع التشفير" to enc)
                    if (pass.isNotEmpty()) add("كلمة المرور" to pass)
                }
                val warn = if (enc.contains("مفتوحة") || enc.equals("nopass", ignoreCase = true)) {
                    "تنبيه: هذه الشبكة غير مشفّرة. تجنّب إدخال بيانات حساسة عليها."
                } else null
                ParsedBarcode(
                    rawValue = trimmed,
                    recordType = recordType,
                    formatLabel = formatLabel,
                    kind = ParsedContentKind.WIFI,
                    title = ssid,
                    details = details,
                    safetyWarning = warn
                )
            }
            barcode?.valueType == Barcode.TYPE_PHONE ||
                trimmed.startsWith("tel:", ignoreCase = true) -> {
                val number = barcode?.phone?.number ?: trimmed.removePrefix("tel:").removePrefix("TEL:")
                ParsedBarcode(
                    rawValue = trimmed,
                    recordType = recordType,
                    formatLabel = formatLabel,
                    kind = ParsedContentKind.PHONE,
                    title = number,
                    details = listOf("رقم الهاتف" to number),
                    openableUri = "tel:$number"
                )
            }
            barcode?.valueType == Barcode.TYPE_EMAIL ||
                trimmed.startsWith("mailto:", ignoreCase = true) -> {
                val email = barcode?.email?.address ?: trimmed.removePrefix("mailto:")
                val subject = barcode?.email?.subject.orEmpty()
                val details = buildList {
                    add("البريد الإلكتروني" to email)
                    if (subject.isNotBlank()) add("الموضوع" to subject)
                }
                ParsedBarcode(
                    rawValue = trimmed,
                    recordType = recordType,
                    formatLabel = formatLabel,
                    kind = ParsedContentKind.EMAIL,
                    title = email,
                    details = details,
                    openableUri = "mailto:$email"
                )
            }
            barcode?.valueType == Barcode.TYPE_SMS ||
                trimmed.startsWith("smsto:", ignoreCase = true) ||
                trimmed.startsWith("sms:", ignoreCase = true) -> {
                val num = barcode?.sms?.phoneNumber ?: trimmed.substringAfter(":").substringBefore(":")
                val msg = barcode?.sms?.message ?: trimmed.substringAfterLast(":", "")
                ParsedBarcode(
                    rawValue = trimmed,
                    recordType = recordType,
                    formatLabel = formatLabel,
                    kind = ParsedContentKind.SMS,
                    title = num,
                    details = buildList {
                        add("الرقم" to num)
                        if (msg.isNotBlank()) add("الرسالة" to msg)
                    },
                    openableUri = "smsto:$num"
                )
            }
            barcode?.valueType == Barcode.TYPE_GEO ||
                trimmed.startsWith("geo:", ignoreCase = true) -> {
                val lat = barcode?.geoPoint?.lat
                val lng = barcode?.geoPoint?.lng
                val coordText = if (lat != null && lng != null) "$lat, $lng" else trimmed.removePrefix("geo:")
                ParsedBarcode(
                    rawValue = trimmed,
                    recordType = recordType,
                    formatLabel = formatLabel,
                    kind = ParsedContentKind.GEO,
                    title = "إحداثيات جغرافية",
                    details = listOf("الموقع" to coordText),
                    openableUri = "geo:$coordText?q=$coordText"
                )
            }
            barcode?.valueType == Barcode.TYPE_CONTACT_INFO ||
                trimmed.startsWith("BEGIN:VCARD", ignoreCase = true) -> {
                val name = barcode?.contactInfo?.name?.formattedName ?: "جهة اتصال"
                val phones = barcode?.contactInfo?.phones?.joinToString(" • ") { it.number.orEmpty() }.orEmpty()
                val emails = barcode?.contactInfo?.emails?.joinToString(" • ") { it.address.orEmpty() }.orEmpty()
                val details = buildList {
                    add("الاسم" to name)
                    if (phones.isNotBlank()) add("الهاتف" to phones)
                    if (emails.isNotBlank()) add("البريد" to emails)
                }
                ParsedBarcode(
                    rawValue = trimmed,
                    recordType = recordType,
                    formatLabel = formatLabel,
                    kind = ParsedContentKind.CONTACT,
                    title = name,
                    details = details
                )
            }
            recordType == RecordType.BARCODE && trimmed.all { it.isDigit() } && trimmed.length >= 6 -> {
                ParsedBarcode(
                    rawValue = trimmed,
                    recordType = RecordType.BARCODE,
                    formatLabel = formatLabel,
                    kind = ParsedContentKind.PRODUCT,
                    title = "باركود $formatLabel",
                    details = listOf("رمز المنتج" to trimmed, "نوع الترميز" to formatLabel)
                )
            }
            else -> {
                ParsedBarcode(
                    rawValue = trimmed,
                    recordType = recordType,
                    formatLabel = formatLabel,
                    kind = ParsedContentKind.TEXT,
                    title = trimmed.take(42).ifBlank { "رمز بدون نص" },
                    details = listOf("المحتوى" to trimmed)
                )
            }
        }
    }

    private fun extractWifiField(raw: String, key: String): String? {
        val regex = Regex("$key:([^;]*)")
        return regex.find(raw)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    fun analyzeUrlSafety(url: String): String? {
        val lower = url.lowercase()
        val shorteners = listOf("bit.ly", "tinyurl.com", "t.co", "rb.gy", "is.gd", "shorturl.at")
        val host = runCatching { android.net.Uri.parse(url).host.orEmpty().lowercase() }.getOrDefault("")
        val ipRegex = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
        return when {
            lower.startsWith("http://") ->
                "تحذير: الرابط يستخدم HTTP غير المشفّر. تأكّد من المصدر قبل فتحه."
            ipRegex.matches(host) ->
                "تحذير: يشير الرابط مباشرة إلى عنوان IP ($host) وليس نطاقًا موثقًا."
            shorteners.any { host == it || host.endsWith(".$it") } ->
                "تنبيه: هذا رابط مختصر يخفي الوجهة الحقيقية. افتحه فقط إذا كنت تثق بالمرسل."
            else -> null
        }
    }

    fun formatName(format: Int): String = when (format) {
        Barcode.FORMAT_QR_CODE -> "QR"
        Barcode.FORMAT_EAN_13 -> "EAN-13"
        Barcode.FORMAT_EAN_8 -> "EAN-8"
        Barcode.FORMAT_UPC_A -> "UPC-A"
        Barcode.FORMAT_UPC_E -> "UPC-E"
        Barcode.FORMAT_CODE_128 -> "CODE-128"
        Barcode.FORMAT_CODE_39 -> "CODE-39"
        Barcode.FORMAT_CODE_93 -> "CODE-93"
        Barcode.FORMAT_ITF -> "ITF"
        Barcode.FORMAT_DATA_MATRIX -> "DATA MATRIX"
        Barcode.FORMAT_PDF417 -> "PDF417"
        Barcode.FORMAT_AZTEC -> "AZTEC"
        Barcode.FORMAT_CODABAR -> "CODABAR"
        else -> "BARCODE"
    }
}
