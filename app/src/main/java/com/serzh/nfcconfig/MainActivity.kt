
package com.serzh.nfcconfig 
// ============================================================
// NFC Tag Automations — אפליקציית אוטומציות לתגי NTAG 213
// קוד ל־Code on the Go: פרויקט Kotlin, תבנית Views (לא Compose)
// שומרים את שורת ה־package הראשונה בקובץ MainActivity.kt,
// מוחקים את כל מה שמתחתיה ומדביקים את כל הקוד הזה במקומה.
// בנוסף חובה להוסיף הרשאות ב־AndroidManifest.xml (הוראות בצ'אט).
// ============================================================

import android.Manifest // הרשאות מערכת
import android.app.Activity // מסך ראשי
import android.app.AlertDialog // חלונות דו־שיח
import android.app.NotificationChannel // ערוץ התראות
import android.app.NotificationManager // מנהל התראות
import android.content.ClipData // לוח גזירים
import android.content.ClipboardManager // מנהל לוח גזירים
import android.content.ContentValues // ערכים למסד הנתונים
import android.content.Context // הקשר מערכת
import android.content.Intent // פעולות בין אפליקציות
import android.content.pm.PackageManager // בדיקת הרשאות ואפליקציות
import android.database.sqlite.SQLiteDatabase // בסיס נתונים
import android.database.sqlite.SQLiteOpenHelper // עוזר ליצירת בסיס נתונים
import android.graphics.Color // צבעים
import android.graphics.Typeface // גופנים
import android.graphics.drawable.GradientDrawable // רקעים מעוגלים
import android.hardware.camera2.CameraManager // פנס
import android.media.AudioManager // שמע
import android.net.Uri // קישורים
import android.nfc.NdefMessage // הודעת NDEF על התג
import android.nfc.NdefRecord // רשומת NDEF
import android.nfc.NfcAdapter // מתאם NFC
import android.nfc.Tag // תג NFC שנסרק
import android.nfc.tech.MifareUltralight // גישה ישירה לדפי NTAG
import android.nfc.tech.Ndef // קריאת NDEF
import android.os.Build // גרסת אנדרואיד
import android.os.Bundle // מצב מסך
import android.os.Handler // תזמון פעולות
import android.os.Looper // לולאת ממשק
import android.os.VibrationEffect // אפקט רטט
import android.os.Vibrator // מנוע רטט
import android.provider.AlarmClock // שעון מעורר וטיימר
import android.provider.Settings // הגדרות מערכת
import android.speech.tts.TextToSpeech // הקראה בקול
import android.text.InputType // סוגי קלט
import android.view.Gravity // יישור
import android.view.KeyEvent // מקשי מדיה
import android.view.View // רכיב תצוגה
import android.widget.AdapterView // אירועי בחירה
import android.widget.ArrayAdapter // מתאם לרשימות בחירה
import android.widget.Button // כפתור
import android.widget.EditText // שדה טקסט
import android.widget.LinearLayout // פריסה אנכית/אופקית
import android.widget.ScrollView // גלילה
import android.widget.Spinner // רשימת בחירה
import android.widget.TextView // טקסט
import android.widget.Toast // הודעה קצרה
import androidx.appcompat.app.AppCompatActivity // מסך תואם לתבנית Views
import org.json.JSONArray // מערך JSON לגיבוי
import org.json.JSONObject // אובייקט JSON לגיבוי
import java.io.BufferedReader // קריאת קובץ ייבוא
import java.io.InputStreamReader // קריאת קובץ ייבוא
import java.net.HttpURLConnection // בקשות HTTP
import java.net.URL // כתובת אינטרנט
import java.net.URLEncoder // קידוד כתובות
import java.security.MessageDigest // גיבוב סיסמה
import java.text.SimpleDateFormat // פורמט תאריך
import java.util.Date // תאריך
import java.util.Locale // שפה ואזור

// ---------- מודלי נתונים ----------
// תג אחד כפי שהוא נשמר בבסיס הנתונים בטלפון
data class TagInfo(
    var uid: String,        // מזהה ייחודי של התג
    var name: String,       // שם שהמשתמש נתן
    var category: String,   // HOME / WORK / CAR / OTHER / מותאם אישית
    var color: String,      // צבע כרטיס
    var icon: String,       // סמל אימוג'י
    var state: Int,         // 0 = OFF, 1 = ON
    var dataType: String,   // סוג המידע שנכתב על התג
    var dataValue: String,  // ערך עיקרי של המידע
    var dataExtra: String   // ערך נוסף (סיסמת Wi-Fi / טלפון איש קשר)
)

// פעולת אוטומציה אחת בתוך רשימת ON או OFF
data class ActionItem(
    var id: Long,
    var uid: String,
    var phase: String, // ON או OFF
    var sort: Int,
    var type: String,
    var p1: String,
    var p2: String
)

// פעולת כתיבה שממתינה לסריקת התג המתאים
data class PendingOp(val kind: String, val uid: String) // WRITE / ERASE / PROTECT / UNPROTECT

class MainActivity : AppCompatActivity() {

    // ---------- משתני מצב ----------
    private lateinit var db: Db // בסיס הנתונים
    private var nfc: NfcAdapter? = null // מתאם NFC, יכול להיות חסר
    private var screen = "SCAN" // המסך הנוכחי
    private var editingUid: String? = null // התג שנערך כרגע
    private var searchQuery = "" // חיפוש ברשימת התגים
    private var filterCat = "ALL" // סינון קטגוריה
    private var lastScanText = "" // תוצאת הסריקה האחרונה
    private var pendingOp: PendingOp? = null // כתיבה ממתינה
    private var lastUid = "" // מניעת סריקה כפולה
    private var lastUidTime = 0L // זמן הסריקה האחרונה
    private var dialogOpen = false // מניעת חלונות כפולים
    private var tts: TextToSpeech? = null // מנוע הקראה
    private var torchOn = false // מצב פנס ידוע
    private var torchCameraId: String? = null // מזהה מצלמה עם פנס
    private val handler = Handler(Looper.getMainLooper()) // תזמון בממשק

    // שדות מסך העריכה, כדי לקרוא אותם בשמירה
    private var edName: EditText? = null
    private var edCategory: Spinner? = null
    private var edCustomCat: EditText? = null
    private var edIcon: Spinner? = null
    private var edColor: Spinner? = null
    private var edDataType: Spinner? = null
    private var edDataValue: EditText? = null
    private var edDataExtra: EditText? = null

    // קטגוריות, סמלים וצבעים קבועים
    private val categories = listOf("HOME", "WORK", "CAR", "OTHER")
    private val icons = listOf("🏠", "💼", "🚗", "⭐", "🔑", "💡", "🎵", "🛏️", "🚪", "☕", "🏋️", "📦", "❤️", "🌙", "⚡", "📌")
    private val colorNames = listOf("Blue", "Green", "Orange", "Purple", "Red", "Teal", "Pink", "Gray")
    private val colorHex = listOf("#2563EB", "#16A34A", "#EA580C", "#9333EA", "#DC2626", "#0D9488", "#DB2777", "#4B5563")
    private val dataTypes = listOf("NONE", "TEXT", "URL", "PHONE", "GEO", "WIFI", "CONTACT")

    // כל סוגי פעולות האוטומציה
    private val actionTypes = listOf(
        "OPEN_APP", "OPEN_URL", "FLASHLIGHT", "VOLUME", "RINGER", "BRIGHTNESS",
        "MEDIA", "VIBRATE", "TTS", "SAY_TIME", "MESSAGE", "NOTIFICATION",
        "CLIPBOARD", "CALL", "WHATSAPP", "SMS", "EMAIL", "NAVIGATE", "OPEN_MAP",
        "TIMER", "ALARM", "SETTINGS", "HTTP", "DELAY", "COUNTER", "COUNTER_DEC",
        "COUNTER_RESET", "TIME_LOG", "OPEN_CAMERA", "ROTATION", "DND"
    )

    // ---------- שפה: English / Russian ----------
    private fun lang(): String = getSharedPreferences("prefs", MODE_PRIVATE).getString("lang", "en") ?: "en"
    private fun setLang(l: String) = getSharedPreferences("prefs", MODE_PRIVATE).edit().putString("lang", l).apply()

    // מילון ממשק: מפתח -> (English, Russian)
    private val strings = mapOf(
        "app_name" to ("NFC Automations" to "NFC-автоматизация"),
        "scan" to ("Scan" to "Сканировать"),
        "tags" to ("Tags" to "Метки"),
        "history" to ("History" to "История"),
        "settings" to ("Settings" to "Настройки"),
        "scan_hint" to ("Open this screen and touch an NTAG213 tag to the back of the phone." to "Откройте этот экран и приложите метку NTAG213 к задней панели телефона."),
        "nfc_missing" to ("This phone has no NFC." to "В этом телефоне нет NFC."),
        "nfc_off" to ("NFC is turned off. Turn it on in phone settings." to "NFC выключен. Включите его в настройках телефона."),
        "nfc_ready" to ("NFC is ready. Waiting for a tag…" to "NFC готов. Ожидание метки…"),
        "unknown_tag" to ("New tag found" to "Найдена новая метка"),
        "unknown_q" to ("Give it a name and category. You can add automations right after." to "Дайте ей имя и категорию. Сразу после этого можно добавить автоматизацию."),
        "name" to ("Name" to "Имя"),
        "category" to ("Category" to "Категория"),
        "custom_category" to ("Custom category (optional)" to "Своя категория (необязательно)"),
        "create" to ("Create" to "Создать"),
        "cancel" to ("Cancel" to "Отмена"),
        "save" to ("Save" to "Сохранить"),
        "delete" to ("Delete" to "Удалить"),
        "edit" to ("Edit" to "Изменить"),
        "search" to ("Search tags…" to "Поиск меток…"),
        "all" to ("All" to "Все"),
        "home" to ("Home" to "Дом"),
        "work" to ("Work" to "Работа"),
        "car" to ("Car" to "Машина"),
        "other" to ("Other" to "Другое"),
        "no_tags" to ("No tags yet. Scan a blank tag on the Scan screen to add your first one." to "Меток пока нет. Отсканируйте пустую метку на экране сканирования, чтобы добавить первую."),
        "state" to ("State" to "Состояние"),
        "run_on" to ("Run ON actions" to "Выполнить действия ON"),
        "run_off" to ("Run OFF actions" to "Выполнить действия OFF"),
        "reset_state" to ("Reset state to OFF" to "Сбросить состояние в OFF"),
        "icon" to ("Icon" to "Значок"),
        "color" to ("Color" to "Цвет"),
        "tag_data" to ("Information written on the tag" to "Информация, записываемая на метку"),
        "data_none" to ("Nothing (automation only)" to "Ничего (только автоматизация)"),
        "data_text" to ("Text note" to "Текстовая заметка"),
        "data_url" to ("Website link (URL)" to "Ссылка на сайт (URL)"),
        "data_phone" to ("Phone number" to "Номер телефона"),
        "data_geo" to ("Place / address" to "Место / адрес"),
        "data_wifi" to ("Wi-Fi network" to "Сеть Wi-Fi"),
        "data_contact" to ("Contact card" to "Карточка контакта"),
        "data_value" to ("Value" to "Значение"),
        "data_extra" to ("Extra value" to "Дополнительное значение"),
        "write_tag" to ("Write information to tag" to "Записать информацию на метку"),
        "erase_tag" to ("Erase tag information" to "Стереть информацию с метки"),
        "protect_tag" to ("Password-protect writing" to "Защитить запись паролем"),
        "unprotect_tag" to ("Remove write protection" to "Снять защиту записи"),
        "touch_tag" to ("Now touch the same tag to the phone…" to "Теперь приложите ту же метку к телефону…"),
        "wrong_tag" to ("That is a different tag. Operation cancelled." to "Это другая метка. Операция отменена."),
        "on_actions" to ("ON actions — first scan" to "Действия ON — первое сканирование"),
        "off_actions" to ("OFF actions — second scan" to "Действия OFF — второе сканирование"),
        "add_action" to ("+ Add action" to "+ Добавить действие"),
        "no_actions" to ("No actions yet." to "Действий пока нет."),
        "action_type" to ("Action" to "Действие"),
        "choose_app" to ("Choose app" to "Выбрать приложение"),
        "delete_tag_q" to ("Delete this tag and its automations from the phone? The tag itself is not erased." to "Удалить эту метку и её автоматизацию из телефона? Сама метка не стирается."),
        "saved" to ("Saved" to "Сохранено"),
        "deleted" to ("Deleted" to "Удалено"),
        "language" to ("Language" to "Язык"),
        "master_password" to ("Master tag password" to "Главный пароль меток"),
        "password_hint" to ("One password protects writing on all your tags. Reading stays open. If you forget it, protected tags can never be rewritten — write it down somewhere safe." to "Один пароль защищает запись на всех метках. Чтение остаётся открытым. Если вы его забудете, защищённые метки нельзя будет перезаписать никогда — запишите его в надёжном месте."),
        "set_password" to ("Set / change master password" to "Установить / изменить главный пароль"),
        "password_set" to ("Master password is set." to "Главный пароль установлен."),
        "password_not_set" to ("Master password is not set yet." to "Главный пароль пока не установлен."),
        "new_password" to ("New password" to "Новый пароль"),
        "repeat_password" to ("Repeat password" to "Повторите пароль"),
        "passwords_differ" to ("Passwords do not match." to "Пароли не совпадают."),
        "need_password" to ("Set a master password in Settings first." to "Сначала установите главный пароль в настройках."),
        "backup" to ("Backup" to "Резервная копия"),
        "export" to ("Export backup (JSON)" to "Экспорт копии (JSON)"),
        "import" to ("Import backup (JSON)" to "Импорт копии (JSON)"),
        "import_q" to ("Importing replaces all tags, automations and history on this phone. Continue?" to "Импорт заменит все метки, автоматизацию и историю в этом телефоне. Продолжить?"),
        "exported" to ("Backup exported." to "Копия экспортирована."),
        "imported" to ("Backup imported." to "Копия импортирована."),
        "clear_history" to ("Clear history" to "Очистить историю"),
        "no_history" to ("No scans yet." to "Сканирований пока нет."),
        "help" to ("How it works" to "Как это работает"),
        "help_text" to (
            "1. Scan a blank NTAG213 tag and give it a name.\n" +
            "2. Add ON actions (first scan) and OFF actions (second scan). Actions run in order, only while this app is open.\n" +
            "3. Optionally write information onto the tag itself: text, link, Wi-Fi, contact and more. NTAG213 holds only about 144 bytes, so keep it short.\n" +
            "4. Optionally protect writing with your master password, so nobody else can rewrite your tags.\n" +
            "5. Stick the tag at home, at work or in the car, open the app and touch the phone to it.\n\n" +
            "Automations are stored in the phone, so you can change them any time without rewriting the tag."
            to
            "1. Отсканируйте пустую метку NTAG213 и дайте ей имя.\n" +
            "2. Добавьте действия ON (первое сканирование) и OFF (второе сканирование). Действия выполняются по порядку и только пока приложение открыто.\n" +
            "3. При желании запишите информацию на саму метку: текст, ссылку, Wi-Fi, контакт и другое. В NTAG213 всего около 144 байт, поэтому пишите коротко.\n" +
            "4. При желании защитите запись главным паролем, чтобы никто другой не мог перезаписать ваши метки.\n" +
            "5. Приклейте метку дома, на работе или в машине, откройте приложение и приложите к ней телефон.\n\n" +
            "Автоматизация хранится в телефоне, поэтому её можно менять в любой момент, не перезаписывая метку."
        ),
        "scanned" to ("Scanned" to "Отсканировано"),
        "too_big" to ("This information is too long for NTAG213 (144 bytes). Shorten it." to "Эта информация слишком длинная для NTAG213 (144 байта). Сократите её."),
        "write_ok" to ("Information written to the tag." to "Информация записана на метку."),
        "erase_ok" to ("Tag information erased." to "Информация с метки стёрта."),
        "protect_ok" to ("Write protection is ON for this tag." to "Защита записи для этой метки включена."),
        "unprotect_ok" to ("Write protection removed." to "Защита записи снята."),
        "error" to ("Error" to "Ошибка"),
        "back" to ("← Back" to "← Назад"),
        "uid" to ("Tag ID" to "ID метки"),
        "on_tag" to ("On the tag" to "На метке"),
        "test" to ("Test" to "Проверка")
    )

    // Получение строки на выбранном языке
    private fun t(key: String): String {
        val pair = strings[key] ?: return key
        return if (lang() == "ru") pair.second else pair.first
    }

    // Название категории на выбранном языке
    private fun catName(cat: String): String = when (cat) {
        "HOME" -> t("home"); "WORK" -> t("work"); "CAR" -> t("car"); "OTHER" -> t("other"); else -> cat
    }

    // Название типа данных на теге
    private fun dataTypeName(type: String): String = when (type) {
        "TEXT" -> t("data_text"); "URL" -> t("data_url"); "PHONE" -> t("data_phone")
        "GEO" -> t("data_geo"); "WIFI" -> t("data_wifi"); "CONTACT" -> t("data_contact")
        else -> t("data_none")
    }

    // Название типа действия на выбранном языке
    private fun actionName(type: String): String {
        val ru = lang() == "ru"
        return when (type) {
            "OPEN_APP" -> if (ru) "Открыть приложение" else "Open app"
            "OPEN_URL" -> if (ru) "Открыть ссылку" else "Open link"
            "FLASHLIGHT" -> if (ru) "Фонарь" else "Flashlight"
            "VOLUME" -> if (ru) "Громкость" else "Volume"
            "RINGER" -> if (ru) "Режим звука" else "Sound mode"
            "BRIGHTNESS" -> if (ru) "Яркость экрана" else "Screen brightness"
            "MEDIA" -> if (ru) "Музыка / медиа" else "Music / media"
            "VIBRATE" -> if (ru) "Вибрация" else "Vibrate"
            "TTS" -> if (ru) "Произнести текст" else "Speak text"
            "SAY_TIME" -> if (ru) "Произнести время" else "Speak the time"
            "MESSAGE" -> if (ru) "Показать сообщение" else "Show message"
            "NOTIFICATION" -> if (ru) "Уведомление" else "Notification"
            "CLIPBOARD" -> if (ru) "Скопировать текст" else "Copy text"
            "CALL" -> if (ru) "Позвонить (набор)" else "Call (dialer)"
            "WHATSAPP" -> "WhatsApp"
            "SMS" -> "SMS"
            "EMAIL" -> if (ru) "Письмо e-mail" else "E-mail"
            "NAVIGATE" -> if (ru) "Навигация" else "Navigation"
            "OPEN_MAP" -> if (ru) "Открыть на карте" else "Open on map"
            "TIMER" -> if (ru) "Таймер" else "Timer"
            "ALARM" -> if (ru) "Будильник" else "Alarm"
            "SETTINGS" -> if (ru) "Открыть настройки" else "Open settings"
            "HTTP" -> if (ru) "HTTP-запрос (умный дом)" else "HTTP request (smart home)"
            "DELAY" -> if (ru) "Пауза" else "Wait"
            "COUNTER" -> if (ru) "Счётчик +1" else "Counter +1"
            "COUNTER_DEC" -> if (ru) "Счётчик −1" else "Counter −1"
            "COUNTER_RESET" -> if (ru) "Сбросить счётчик" else "Reset counter"
            "TIME_LOG" -> if (ru) "Отметка времени (приход/уход)" else "Time log (in/out)"
            "OPEN_CAMERA" -> if (ru) "Открыть камеру" else "Open camera"
            "ROTATION" -> if (ru) "Поворот экрана" else "Screen rotation"
            "DND" -> if (ru) "Не беспокоить" else "Do not disturb"
            else -> type
        }
    }

    // Подсказка, что вводить в поля действия
    private fun actionHint(type: String): String {
        val ru = lang() == "ru"
        return when (type) {
            "OPEN_APP" -> if (ru) "Нажмите «Выбрать приложение»." else "Tap “Choose app”."
            "OPEN_URL" -> if (ru) "Поле 1: адрес, например https://example.com" else "Field 1: address, e.g. https://example.com"
            "FLASHLIGHT" -> if (ru) "Поле 1: on / off / toggle" else "Field 1: on / off / toggle"
            "VOLUME" -> if (ru) "Поле 1: громкость 0–100. Поле 2: music / ring / alarm / notification" else "Field 1: volume 0–100. Field 2: music / ring / alarm / notification"
            "RINGER" -> if (ru) "Поле 1: normal / vibrate / silent" else "Field 1: normal / vibrate / silent"
            "BRIGHTNESS" -> if (ru) "Поле 1: яркость 0–100" else "Field 1: brightness 0–100"
            "MEDIA" -> if (ru) "Поле 1: play_pause / next / previous / stop" else "Field 1: play_pause / next / previous / stop"
            "VIBRATE" -> if (ru) "Поле 1: миллисекунды, например 300" else "Field 1: milliseconds, e.g. 300"
            "TTS" -> if (ru) "Поле 1: текст для произношения" else "Field 1: text to speak"
            "MESSAGE" -> if (ru) "Поле 1: текст сообщения" else "Field 1: message text"
            "NOTIFICATION" -> if (ru) "Поле 1: заголовок. Поле 2: текст" else "Field 1: title. Field 2: text"
            "CLIPBOARD" -> if (ru) "Поле 1: текст для копирования" else "Field 1: text to copy"
            "CALL" -> if (ru) "Поле 1: номер телефона" else "Field 1: phone number"
            "WHATSAPP" -> if (ru) "Поле 1: номер с кодом страны. Поле 2: текст сообщения" else "Field 1: number with country code. Field 2: message text"
            "SMS" -> if (ru) "Поле 1: номер. Поле 2: текст" else "Field 1: number. Field 2: text"
            "EMAIL" -> if (ru) "Поле 1: адрес. Поле 2: тема письма" else "Field 1: address. Field 2: subject"
            "NAVIGATE" -> if (ru) "Поле 1: адрес назначения" else "Field 1: destination address"
            "OPEN_MAP" -> if (ru) "Поле 1: адрес или место" else "Field 1: address or place"
            "TIMER" -> if (ru) "Поле 1: секунды. Поле 2: подпись" else "Field 1: seconds. Field 2: label"
            "ALARM" -> if (ru) "Поле 1: время ЧЧ:ММ. Поле 2: подпись" else "Field 1: time HH:MM. Field 2: label"
            "SETTINGS" -> if (ru) "Поле 1: wifi / bluetooth / nfc / airplane / display / sound / location / apps / volume" else "Field 1: wifi / bluetooth / nfc / airplane / display / sound / location / apps / volume"
            "HTTP" -> if (ru) "Поле 1: URL. Поле 2: GET или POST:тело" else "Field 1: URL. Field 2: GET or POST:body"
            "DELAY" -> if (ru) "Поле 1: секунды паузы" else "Field 1: seconds to wait"
            "COUNTER", "COUNTER_DEC", "COUNTER_RESET" -> if (ru) "Поле 1: название счётчика, например «Вода»" else "Field 1: counter name, e.g. “Water”"
            "TIME_LOG" -> if (ru) "Поле 1: название, например «Работа»" else "Field 1: name, e.g. “Work”"
            "ROTATION" -> if (ru) "Поле 1: on (автоповорот) / off" else "Field 1: on (auto-rotate) / off"
            "DND" -> if (ru) "Поле 1: on / off" else "Field 1: on / off"
            else -> ""
        }
    }

    // ---------- Жизненный цикл / жизненный цикл экрана ----------
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db(this) // Открываем базу данных
        nfc = NfcAdapter.getDefaultAdapter(this) // Получаем NFC-адаптер
        // Запрашиваем разрешение на уведомления на Android 13+
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }
        // Следим за состоянием фонаря, чтобы toggle работал правильно
        try {
            val cm = getSystemService(CameraManager::class.java)
            torchCameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { torchOn = enabled }
            }, handler)
        } catch (e: Exception) { /* Фонарь недоступен — не страшно */ }
        showScreen("SCAN") // Показываем экран сканирования
    }

    override fun onResume() {
        super.onResume()
        // Включаем чтение NFC, только пока приложение открыто
        val adapter = nfc ?: return
        if (adapter.isEnabled) {
            val flags = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V
            adapter.enableReaderMode(this, { tag -> onTagScanned(tag) }, flags, null)
        }
    }

    override fun onPause() {
        super.onPause()
        nfc?.disableReaderMode(this) // Выключаем чтение NFC в фоне
    }

    override fun onDestroy() {
        tts?.shutdown() // Останавливаем синтезатор речи
        super.onDestroy()
    }

    // ---------- База данных SQLite ----------
    inner class Db(context: Context) : SQLiteOpenHelper(context, "nfc_automations.db", null, 1) {
        override fun onCreate(database: SQLiteDatabase) {
            // Таблица меток
            database.execSQL("CREATE TABLE tags(uid TEXT PRIMARY KEY, name TEXT, category TEXT, color TEXT, icon TEXT, state INTEGER, data_type TEXT, data_value TEXT, data_extra TEXT)")
            // Таблица действий автоматизации
            database.execSQL("CREATE TABLE actions(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT, phase TEXT, sort INTEGER, type TEXT, p1 TEXT, p2 TEXT)")
            // Таблица истории сканирований
            database.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT, name TEXT, time INTEGER, event TEXT, details TEXT)")
        }
        override fun onUpgrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) { /* Пока одна версия */ }

        fun allTags(): List<TagInfo> {
            val list = mutableListOf<TagInfo>()
            val c = readableDatabase.rawQuery("SELECT * FROM tags ORDER BY category, name", null)
            while (c.moveToNext()) list.add(readTag(c))
            c.close(); return list
        }
        fun tag(uid: String): TagInfo? {
            val c = readableDatabase.rawQuery("SELECT * FROM tags WHERE uid=?", arrayOf(uid))
            val result = if (c.moveToFirst()) readTag(c) else null
            c.close(); return result
        }
        private fun readTag(c: android.database.Cursor): TagInfo = TagInfo(
            c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4),
            c.getInt(5), c.getString(6), c.getString(7), c.getString(8)
        )
        fun saveTag(tag: TagInfo) {
            val v = ContentValues().apply {
                put("uid", tag.uid); put("name", tag.name); put("category", tag.category)
                put("color", tag.color); put("icon", tag.icon); put("state", tag.state)
                put("data_type", tag.dataType); put("data_value", tag.dataValue); put("data_extra", tag.dataExtra)
            }
            writableDatabase.insertWithOnConflict("tags", null, v, SQLiteDatabase.CONFLICT_REPLACE)
        }
        fun deleteTag(uid: String) {
            writableDatabase.delete("tags", "uid=?", arrayOf(uid))
            writableDatabase.delete("actions", "uid=?", arrayOf(uid))
        }
        fun actions(uid: String, phase: String): List<ActionItem> {
            val list = mutableListOf<ActionItem>()
            val c = readableDatabase.rawQuery("SELECT * FROM actions WHERE uid=? AND phase=? ORDER BY sort, id", arrayOf(uid, phase))
            while (c.moveToNext()) list.add(ActionItem(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3), c.getString(4), c.getString(5), c.getString(6)))
            c.close(); return list
        }
        fun saveAction(action: ActionItem) {
            val v = ContentValues().apply {
                put("uid", action.uid); put("phase", action.phase); put("sort", action.sort)
                put("type", action.type); put("p1", action.p1); put("p2", action.p2)
            }
            if (action.id == 0L) writableDatabase.insert("actions", null, v)
            else writableDatabase.update("actions", v, "id=?", arrayOf(action.id.toString()))
        }
        fun deleteAction(id: Long) = writableDatabase.delete("actions", "id=?", arrayOf(id.toString()))
        fun addHistory(uid: String, name: String, event: String, details: String) {
            val v = ContentValues().apply {
                put("uid", uid); put("name", name); put("time", System.currentTimeMillis())
                put("event", event); put("details", details)
            }
            writableDatabase.insert("history", null, v)
        }
        fun history(): List<String> {
            val list = mutableListOf<String>()
            val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            val c = readableDatabase.rawQuery("SELECT name, time, event, details FROM history ORDER BY id DESC LIMIT 300", null)
            while (c.moveToNext()) list.add("${fmt.format(Date(c.getLong(1)))} — ${c.getString(0)} — ${c.getString(2)}\n${c.getString(3)}")
            c.close(); return list
        }
        fun clearHistory() = writableDatabase.delete("history", null, null)
        fun clearAll() {
            writableDatabase.delete("tags", null, null)
            writableDatabase.delete("actions", null, null)
            writableDatabase.delete("history", null, null)
        }
    }

    // ---------- Помощники интерфейса ----------
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun tv(text: String, size: Float = 16f, bold: Boolean = false, color: Int = Color.parseColor("#111827")): TextView =
        TextView(this).apply {
            this.text = text; textSize = size
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setTextColor(color)
            setPadding(0, dp(4), 0, dp(4))
        }

    private fun btn(text: String, bg: String = "#2563EB", fg: Int = Color.WHITE, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text; isAllCaps = false; textSize = 15f
            setTextColor(fg)
            background = GradientDrawable().apply { setColor(Color.parseColor(bg)); cornerRadius = dp(12).toFloat() }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dp(4), 0, dp(4))
            }
            setOnClickListener { onClick() }
        }

    private fun smallBtn(text: String, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text; isAllCaps = false; textSize = 13f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            setOnClickListener { onClick() }
        }

    private fun input(hint: String, value: String = "", multi: Boolean = false): EditText =
        EditText(this).apply {
            this.hint = hint; setText(value); textSize = 16f
            if (multi) { minLines = 2; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

    private fun spinner(items: List<String>, selectedIndex: Int): Spinner =
        Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, items)
            if (selectedIndex in items.indices) setSelection(selectedIndex)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

    private fun card(bg: String = "#FFFFFF"): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bg)); cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#E5E7EB"))
            }
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dp(6), 0, dp(6))
            }
        }

    private fun row(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    // Главный каркас: заголовок, прокручиваемое содержимое, нижняя навигация
    private fun showScreen(name: String) {
        screen = name
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F3F4F6"))
        }
        // Заголовок приложения
        root.addView(TextView(this).apply {
            text = "📶  ${t("app_name")}"; textSize = 22f
            setTypeface(typeface, Typeface.BOLD); setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1E3A8A"))
            setPadding(dp(16), dp(14), dp(16), dp(14))
        })
        // Содержимое экрана
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        when (name) {
            "SCAN" -> buildScan(content)
            "TAGS" -> buildTags(content)
            "EDIT" -> buildEditor(content)
            "HISTORY" -> buildHistory(content)
            "SETTINGS" -> buildSettings(content)
        }
        root.addView(ScrollView(this).apply {
            addView(content)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        })
        // Нижняя навигация из четырёх кнопок
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE); setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        listOf("SCAN" to t("scan"), "TAGS" to t("tags"), "HISTORY" to t("history"), "SETTINGS" to t("settings")).forEach { (key, label) ->
            nav.addView(Button(this).apply {
                text = label; isAllCaps = false; textSize = 13f
                setTextColor(if (screen == key || (key == "TAGS" && screen == "EDIT")) Color.parseColor("#1D4ED8") else Color.parseColor("#6B7280"))
                setBackgroundColor(Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { pendingOp = null; showScreen(key) }
            })
        }
        root.addView(nav)
        setContentView(root)
    }

    // ---------- Экран сканирования ----------
    private fun buildScan(content: LinearLayout) {
        val c = card()
        c.addView(tv("📱", 44f))
        val adapter = nfc
        c.addView(tv(when {
            adapter == null -> t("nfc_missing")
            !adapter.isEnabled -> t("nfc_off")
            else -> t("nfc_ready")
        }, 18f, true))
        c.addView(tv(t("scan_hint")))
        if (pendingOp != null) c.addView(tv("⏳ ${t("touch_tag")}", 16f, true, Color.parseColor("#B45309")))
        content.addView(c)
        if (lastScanText.isNotEmpty()) {
            val result = card("#EFF6FF")
            result.addView(tv(lastScanText, 16f))
            content.addView(result)
        }
        // Быстрый список меток с состоянием
        val tags = db.allTags()
        if (tags.isNotEmpty()) {
            content.addView(tv(t("tags"), 18f, true))
            tags.forEach { tag -> content.addView(tagRow(tag)) }
        }
    }

    // Строка метки в списке
    private fun tagRow(tag: TagInfo): LinearLayout {
        val c = card()
        val top = row()
        top.addView(tv("${tag.icon}  ${tag.name}", 18f, true).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        top.addView(tv(if (tag.state == 1) "● ON" else "○ OFF", 15f, true,
            Color.parseColor(if (tag.state == 1) "#16A34A" else "#9CA3AF")))
        c.addView(top)
        c.addView(tv("${catName(tag.category)}  •  ${t("uid")}: ${tag.uid}", 13f, false, Color.parseColor("#6B7280")))
        val buttons = row()
        buttons.addView(smallBtn(t("edit")) { editingUid = tag.uid; showScreen("EDIT") })
        buttons.addView(smallBtn(t("test") + " ON") { runPhase(tag, "ON", manual = true) })
        buttons.addView(smallBtn(t("test") + " OFF") { runPhase(tag, "OFF", manual = true) })
        c.addView(buttons)
        // Цветная полоса слева через фон карточки-акцента
        c.background = GradientDrawable().apply {
            setColor(Color.WHITE); cornerRadius = dp(16).toFloat()
            setStroke(dp(2), Color.parseColor(tag.color))
        }
        return c
    }

    // ---------- Экран списка меток ----------
    private fun buildTags(content: LinearLayout) {
        // Поиск по имени
        val search = input(t("search"), searchQuery)
        content.addView(search)
        content.addView(btn("🔍 ${t("search")}") {
            searchQuery = search.text.toString().trim(); showScreen("TAGS")
        })
        // Фильтр по категориям
        val filterItems = listOf("ALL") + categories + db.allTags().map { it.category }.filter { it !in categories }.distinct()
        val filterSpinner = spinner(filterItems.map { if (it == "ALL") t("all") else catName(it) }, filterItems.indexOf(filterCat).coerceAtLeast(0))
        filterSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val chosen = filterItems[position]
                if (chosen != filterCat) { filterCat = chosen; showScreen("TAGS") }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        content.addView(filterSpinner)
        // Отфильтрованный список
        val tags = db.allTags().filter { tag ->
            (filterCat == "ALL" || tag.category == filterCat) &&
                (searchQuery.isEmpty() || tag.name.contains(searchQuery, true) || tag.uid.contains(searchQuery, true))
        }
        if (tags.isEmpty()) content.addView(tv(t("no_tags")))
        tags.forEach { tag -> content.addView(tagRow(tag)) }
    }

    // ---------- Экран редактирования метки ----------
    private fun buildEditor(content: LinearLayout) {
        val tag = editingUid?.let { db.tag(it) }
        if (tag == null) { content.addView(tv(t("no_tags"))); return }
        content.addView(btn(t("back"), "#6B7280") { showScreen("TAGS") })
        content.addView(tv("${tag.icon} ${tag.name}", 22f, true))
        content.addView(tv("${t("uid")}: ${tag.uid}  •  ${t("state")}: ${if (tag.state == 1) "ON" else "OFF"}", 13f, false, Color.parseColor("#6B7280")))

        val c = card()
        c.addView(tv(t("name"), 14f, true))
        edName = input(t("name"), tag.name); c.addView(edName)
        c.addView(tv(t("category"), 14f, true))
        edCategory = spinner(categories.map { catName(it) }, categories.indexOf(tag.category).coerceAtLeast(0)); c.addView(edCategory)
        edCustomCat = input(t("custom_category"), if (tag.category in categories) "" else tag.category); c.addView(edCustomCat)
        c.addView(tv(t("icon"), 14f, true))
        edIcon = spinner(icons, icons.indexOf(tag.icon).coerceAtLeast(0)); c.addView(edIcon)
        c.addView(tv(t("color"), 14f, true))
        edColor = spinner(colorNames, colorHex.indexOf(tag.color).coerceAtLeast(0)); c.addView(edColor)
        c.addView(btn("💾 ${t("save")}") { saveEditorFields(); toast(t("saved")); showScreen("EDIT") })
        content.addView(c)

        // Информация, записываемая на саму метку
        val dc = card()
        dc.addView(tv(t("tag_data"), 18f, true))
        edDataType = spinner(dataTypes.map { dataTypeName(it) }, dataTypes.indexOf(tag.dataType).coerceAtLeast(0)); dc.addView(edDataType)
        edDataValue = input(dataValueHint(tag.dataType), tag.dataValue, multi = true); dc.addView(edDataValue)
        edDataExtra = input(dataExtraHint(tag.dataType), tag.dataExtra); dc.addView(edDataExtra)
        // Подсказка меняется при смене типа данных
        edDataType?.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                edDataValue?.hint = dataValueHint(dataTypes[position])
                edDataExtra?.hint = dataExtraHint(dataTypes[position])
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        dc.addView(btn("✍️ ${t("write_tag")}") {
            saveEditorFields()
            val fresh = db.tag(tag.uid) ?: return@btn
            if (buildNdefMessage(fresh) == null) { toast(t("too_big")); return@btn }
            pendingOp = PendingOp("WRITE", tag.uid); showScreen("SCAN"); toast(t("touch_tag"))
        })
        dc.addView(btn("🧹 ${t("erase_tag")}", "#6B7280") {
            pendingOp = PendingOp("ERASE", tag.uid); showScreen("SCAN"); toast(t("touch_tag"))
        })
        dc.addView(btn("🔒 ${t("protect_tag")}", "#B45309") {
            if (masterPwdBytes() == null) { toast(t("need_password")); return@btn }
            pendingOp = PendingOp("PROTECT", tag.uid); showScreen("SCAN"); toast(t("touch_tag"))
        })
        dc.addView(btn("🔓 ${t("unprotect_tag")}", "#6B7280") {
            if (masterPwdBytes() == null) { toast(t("need_password")); return@btn }
            pendingOp = PendingOp("UNPROTECT", tag.uid); showScreen("SCAN"); toast(t("touch_tag"))
        })
        content.addView(dc)

        // Списки действий ON и OFF
        content.addView(actionSection(tag, "ON", t("on_actions")))
        content.addView(actionSection(tag, "OFF", t("off_actions")))

        // Проверка и служебные кнопки
        val tc = card()
        tc.addView(btn("▶️ ${t("run_on")}") { saveEditorFields(); db.tag(tag.uid)?.let { runPhase(it, "ON", manual = true) } })
        tc.addView(btn("⏹️ ${t("run_off")}", "#374151") { saveEditorFields(); db.tag(tag.uid)?.let { runPhase(it, "OFF", manual = true) } })
        tc.addView(btn(t("reset_state"), "#6B7280") {
            val fresh = db.tag(tag.uid) ?: return@btn
            fresh.state = 0; db.saveTag(fresh); showScreen("EDIT")
        })
        tc.addView(btn("🗑️ ${t("delete")}", "#DC2626") {
            AlertDialog.Builder(this).setMessage(t("delete_tag_q"))
                .setPositiveButton(t("delete")) { _, _ -> db.deleteTag(tag.uid); toast(t("deleted")); showScreen("TAGS") }
                .setNegativeButton(t("cancel"), null).show()
        })
        content.addView(tc)
    }

    // Подсказки для полей данных метки
    private fun dataValueHint(type: String): String {
        val ru = lang() == "ru"
        return when (type) {
            "TEXT" -> if (ru) "Текст заметки" else "Note text"
            "URL" -> "https://example.com"
            "PHONE" -> "+972501234567"
            "GEO" -> if (ru) "Адрес или место" else "Address or place"
            "WIFI" -> if (ru) "Имя сети Wi-Fi (SSID)" else "Wi-Fi network name (SSID)"
            "CONTACT" -> if (ru) "Имя контакта" else "Contact name"
            else -> t("data_value")
        }
    }
    private fun dataExtraHint(type: String): String {
        val ru = lang() == "ru"
        return when (type) {
            "WIFI" -> if (ru) "Пароль Wi-Fi (пусто = открытая сеть)" else "Wi-Fi password (empty = open network)"
            "CONTACT" -> if (ru) "Номер телефона контакта" else "Contact phone number"
            else -> t("data_extra")
        }
    }

    // Сохранение полей редактора в базу
    private fun saveEditorFields() {
        val uid = editingUid ?: return
        val tag = db.tag(uid) ?: return
        tag.name = edName?.text?.toString()?.trim()?.ifEmpty { tag.name } ?: tag.name
        val custom = edCustomCat?.text?.toString()?.trim() ?: ""
        tag.category = if (custom.isNotEmpty()) custom else categories[edCategory?.selectedItemPosition ?: 0]
        tag.icon = icons[edIcon?.selectedItemPosition ?: 0]
        tag.color = colorHex[edColor?.selectedItemPosition ?: 0]
        tag.dataType = dataTypes[edDataType?.selectedItemPosition ?: 0]
        tag.dataValue = edDataValue?.text?.toString()?.trim() ?: ""
        tag.dataExtra = edDataExtra?.text?.toString()?.trim() ?: ""
        db.saveTag(tag)
    }

    // Секция действий одной фазы (ON или OFF)
    private fun actionSection(tag: TagInfo, phase: String, title: String): LinearLayout {
        val c = card()
        c.addView(tv(title, 18f, true))
        val actions = db.actions(tag.uid, phase)
        if (actions.isEmpty()) c.addView(tv(t("no_actions"), 14f, false, Color.parseColor("#6B7280")))
        actions.forEachIndexed { index, action ->
            val r = row()
            r.addView(tv("${index + 1}. ${actionName(action.type)}${if (action.p1.isNotEmpty()) " — ${action.p1}" else ""}${if (action.p2.isNotEmpty()) " / ${action.p2}" else ""}", 15f).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            r.addView(smallBtn("⬆️") { moveAction(tag.uid, phase, index, -1) })
            r.addView(smallBtn("⬇️") { moveAction(tag.uid, phase, index, 1) })
            r.addView(smallBtn("✏️") { saveEditorFields(); actionDialog(tag, phase, action) })
            r.addView(smallBtn("🗑️") { saveEditorFields(); db.deleteAction(action.id); showScreen("EDIT") })
            c.addView(r)
        }
        c.addView(btn(t("add_action"), if (phase == "ON") "#16A34A" else "#374151") {
            saveEditorFields(); actionDialog(tag, phase, null)
        })
        return c
    }

    // Перемещение действия вверх/вниз
    private fun moveAction(uid: String, phase: String, index: Int, delta: Int) {
        saveEditorFields()
        val actions = db.actions(uid, phase).toMutableList()
        val target = index + delta
        if (target !in actions.indices) return
        val tmp = actions[index]; actions[index] = actions[target]; actions[target] = tmp
        actions.forEachIndexed { i, a -> a.sort = i; db.saveAction(a) }
        showScreen("EDIT")
    }

    // Диалог создания/редактирования действия
    private fun actionDialog(tag: TagInfo, phase: String, existing: ActionItem?) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(10), dp(20), dp(10))
        }
        val typeSpinner = spinner(actionTypes.map { actionName(it) },
            if (existing != null) actionTypes.indexOf(existing.type).coerceAtLeast(0) else 0)
        val hint = tv("", 13f, false, Color.parseColor("#6B7280"))
        val p1 = input("1", existing?.p1 ?: "")
        val p2 = input("2", existing?.p2 ?: "")
        val chooseAppBtn = btn(t("choose_app"), "#6B7280") { pickApp { pkg, label -> p1.setText(pkg); p2.setText(label) } }
        layout.addView(tv(t("action_type"), 14f, true))
        layout.addView(typeSpinner)
        layout.addView(hint)
        layout.addView(p1); layout.addView(p2); layout.addView(chooseAppBtn)
        fun refresh() {
            val type = actionTypes[typeSpinner.selectedItemPosition]
            hint.text = actionHint(type)
            chooseAppBtn.visibility = if (type == "OPEN_APP") View.VISIBLE else View.GONE
        }
        typeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = refresh()
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        refresh()
        AlertDialog.Builder(this)
            .setTitle(if (phase == "ON") t("on_actions") else t("off_actions"))
            .setView(ScrollView(this).apply { addView(layout) })
            .setPositiveButton(t("save")) { _, _ ->
                val type = actionTypes[typeSpinner.selectedItemPosition]
                val sort = existing?.sort ?: db.actions(tag.uid, phase).size
                db.saveAction(ActionItem(existing?.id ?: 0L, tag.uid, phase, sort, type,
                    p1.text.toString().trim(), p2.text.toString().trim()))
                showScreen("EDIT")
            }
            .setNegativeButton(t("cancel"), null)
            .show()
    }

    // Выбор установленного приложения из списка
    private fun pickApp(onPicked: (String, String) -> Unit) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .distinctBy { it.first }.sortedBy { it.second.lowercase() }
        AlertDialog.Builder(this).setTitle(t("choose_app"))
            .setItems(apps.map { it.second }.toTypedArray()) { _, which ->
                onPicked(apps[which].first, apps[which].second)
            }
            .setNegativeButton(t("cancel"), null).show()
    }

    // ---------- Экран истории ----------
    private fun buildHistory(content: LinearLayout) {
        val items = db.history()
        if (items.isEmpty()) content.addView(tv(t("no_history")))
        items.forEach { line ->
            val c = card(); c.addView(tv(line, 14f)); content.addView(c)
        }
        if (items.isNotEmpty()) content.addView(btn("🧹 ${t("clear_history")}", "#6B7280") {
            db.clearHistory(); showScreen("HISTORY")
        })
    }

    // ---------- Экран настроек ----------
    private fun buildSettings(content: LinearLayout) {
        // Выбор языка интерфейса
        val lc = card()
        lc.addView(tv(t("language"), 18f, true))
        val langSpinner = spinner(listOf("English", "Русский"), if (lang() == "ru") 1 else 0)
        langSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val chosen = if (position == 1) "ru" else "en"
                if (chosen != lang()) { setLang(chosen); showScreen("SETTINGS") }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        lc.addView(langSpinner)
        content.addView(lc)

        // Главный пароль меток
        val pc = card()
        pc.addView(tv("🔒 ${t("master_password")}", 18f, true))
        pc.addView(tv(t("password_hint"), 14f))
        pc.addView(tv(if (masterPwdBytes() != null) t("password_set") else t("password_not_set"), 14f, true,
            Color.parseColor(if (masterPwdBytes() != null) "#16A34A" else "#B45309")))
        pc.addView(btn(t("set_password"), "#B45309") { passwordDialog() })
        content.addView(pc)

        // Резервная копия JSON
        val bc = card()
        bc.addView(tv("💾 ${t("backup")}", 18f, true))
        bc.addView(btn(t("export")) {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "application/json"
                putExtra(Intent.EXTRA_TITLE, "nfc-automations-backup.json")
            }
            startActivityForResult(intent, 101)
        })
        bc.addView(btn(t("import"), "#374151") {
            AlertDialog.Builder(this).setMessage(t("import_q"))
                .setPositiveButton(t("import")) { _, _ ->
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
                    }
                    startActivityForResult(intent, 102)
                }
                .setNegativeButton(t("cancel"), null).show()
        })
        content.addView(bc)

        // Справка
        val hc = card()
        hc.addView(tv("❓ ${t("help")}", 18f, true))
        hc.addView(tv(t("help_text"), 14f))
        content.addView(hc)
    }

    // Диалог установки главного пароля
    private fun passwordDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(10), dp(20), dp(10))
        }
        val first = input(t("new_password")).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val second = input(t("repeat_password")).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        layout.addView(first); layout.addView(second)
        AlertDialog.Builder(this).setTitle(t("master_password")).setView(layout)
            .setPositiveButton(t("save")) { _, _ ->
                val a = first.text.toString(); val b = second.text.toString()
                if (a.isEmpty() || a != b) { toast(t("passwords_differ")); return@setPositiveButton }
                val prefs = getSharedPreferences("prefs", MODE_PRIVATE)
                // Сохраняем предыдущий пароль, чтобы можно было открыть уже защищённые метки
                prefs.getString("pwd_hex", null)?.let { prefs.edit().putString("pwd_prev_hex", it).apply() }
                prefs.edit().putString("pwd_hex", bytesToHex(derivePwd(a))).apply()
                toast(t("password_set")); showScreen("SETTINGS")
            }
            .setNegativeButton(t("cancel"), null).show()
    }

    // Вывод 4-байтного пароля NTAG из пароля пользователя
    private fun derivePwd(password: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest("NTAG213:$password".toByteArray(Charsets.UTF_8)).copyOf(4)

    private fun masterPwdBytes(): ByteArray? =
        getSharedPreferences("prefs", MODE_PRIVATE).getString("pwd_hex", null)?.let { hexToBytes(it) }

    private fun prevPwdBytes(): ByteArray? =
        getSharedPreferences("prefs", MODE_PRIVATE).getString("pwd_prev_hex", null)?.let { hexToBytes(it) }

    private fun bytesToHex(bytes: ByteArray): String = bytes.joinToString("") { "%02X".format(it) }
    private fun hexToBytes(hex: String): ByteArray =
        ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    // ---------- Экспорт / импорт JSON ----------
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        try {
            if (requestCode == 101) { // Экспорт в выбранный файл
                contentResolver.openOutputStream(uri)?.use { it.write(buildBackupJson().toByteArray(Charsets.UTF_8)) }
                toast(t("exported"))
            } else if (requestCode == 102) { // Импорт из выбранного файла
                val text = contentResolver.openInputStream(uri)?.use { stream ->
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                } ?: throw Exception("empty file")
                importBackupJson(text)
                toast(t("imported")); showScreen("TAGS")
            }
        } catch (e: Exception) {
            toast("${t("error")}: ${e.message}")
        }
    }

    // Сборка JSON со всеми метками и действиями
    private fun buildBackupJson(): String {
        val root = JSONObject()
        root.put("app", "nfc-automations"); root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        val tagsArray = JSONArray()
        db.allTags().forEach { tag ->
            val obj = JSONObject()
            obj.put("uid", tag.uid); obj.put("name", tag.name); obj.put("category", tag.category)
            obj.put("color", tag.color); obj.put("icon", tag.icon); obj.put("state", tag.state)
            obj.put("dataType", tag.dataType); obj.put("dataValue", tag.dataValue); obj.put("dataExtra", tag.dataExtra)
            val actionsArray = JSONArray()
            listOf("ON", "OFF").forEach { phase ->
                db.actions(tag.uid, phase).forEach { a ->
                    actionsArray.put(JSONObject().apply {
                        put("phase", a.phase); put("sort", a.sort); put("type", a.type)
                        put("p1", a.p1); put("p2", a.p2)
                    })
                }
            }
            obj.put("actions", actionsArray)
            tagsArray.put(obj)
        }
        root.put("tags", tagsArray)
        return root.toString(2)
    }

    // Восстановление из JSON (заменяет все данные)
    private fun importBackupJson(text: String) {
        val root = JSONObject(text)
        val tagsArray = root.getJSONArray("tags")
        db.clearAll()
        for (i in 0 until tagsArray.length()) {
            val obj = tagsArray.getJSONObject(i)
            val tag = TagInfo(
                obj.getString("uid"), obj.optString("name", "Tag"), obj.optString("category", "OTHER"),
                obj.optString("color", colorHex[0]), obj.optString("icon", "📌"), obj.optInt("state", 0),
                obj.optString("dataType", "NONE"), obj.optString("dataValue", ""), obj.optString("dataExtra", "")
            )
            db.saveTag(tag)
            val actionsArray = obj.optJSONArray("actions") ?: JSONArray()
            for (j in 0 until actionsArray.length()) {
                val a = actionsArray.getJSONObject(j)
                db.saveAction(ActionItem(0L, tag.uid, a.optString("phase", "ON"), a.optInt("sort", j),
                    a.optString("type", "MESSAGE"), a.optString("p1", ""), a.optString("p2", "")))
            }
        }
    }

    // ---------- Сканирование NFC ----------
    private fun onTagScanned(tag: Tag) {
        val uid = bytesToHex(tag.id) // Уникальный номер метки
        val now = System.currentTimeMillis()
        // Защита от повторного срабатывания, пока метка у телефона
        if (uid == lastUid && now - lastUidTime < 2500) return
        lastUid = uid; lastUidTime = now

        // Если ждём запись/защиту — выполняем её для этой метки
        val op = pendingOp
        if (op != null) {
            pendingOp = null
            if (op.uid != uid) {
                runOnUiThread { toast(t("wrong_tag")); showScreen("SCAN") }
                return
            }
            val result = try {
                when (op.kind) {
                    "WRITE" -> { writeTagData(tag, db.tag(uid)!!); t("write_ok") }
                    "ERASE" -> { eraseTagData(tag); t("erase_ok") }
                    "PROTECT" -> { setProtection(tag, true); t("protect_ok") }
                    else -> { setProtection(tag, false); t("unprotect_ok") }
                }
            } catch (e: Exception) { "${t("error")}: ${e.message}" }
            val name = db.tag(uid)?.name ?: uid
            db.addHistory(uid, name, op.kind, result)
            runOnUiThread { lastScanText = result; toast(result); showScreen("SCAN") }
            return
        }

        val known = db.tag(uid)
        if (known == null) {
            // Новая метка: предлагаем создать
            runOnUiThread { if (!dialogOpen) unknownTagDialog(uid, readTagSummary(tag)) }
        } else {
            // Известная метка: переключаем ON/OFF и выполняем действия
            val newState = if (known.state == 1) 0 else 1
            known.state = newState
            db.saveTag(known)
            val phase = if (newState == 1) "ON" else "OFF"
            val summary = readTagSummary(tag)
            runOnUiThread {
                lastScanText = "${known.icon} ${known.name} — $phase" +
                    if (summary.isNotEmpty()) "\n${t("on_tag")}: $summary" else ""
                showScreen("SCAN")
                runPhase(known, phase, manual = false)
            }
        }
    }

    // Диалог создания новой метки
    private fun unknownTagDialog(uid: String, summary: String) {
        dialogOpen = true
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(10), dp(20), dp(10))
        }
        layout.addView(tv("${t("uid")}: $uid", 13f, false, Color.parseColor("#6B7280")))
        if (summary.isNotEmpty()) layout.addView(tv("${t("on_tag")}: $summary", 14f))
        layout.addView(tv(t("unknown_q"), 14f))
        val nameInput = input(t("name"))
        val catSpinner = spinner(categories.map { catName(it) }, 0)
        layout.addView(nameInput); layout.addView(catSpinner)
        AlertDialog.Builder(this).setTitle("🏷️ ${t("unknown_tag")}").setView(layout)
            .setPositiveButton(t("create")) { _, _ ->
                dialogOpen = false
                val name = nameInput.text.toString().trim().ifEmpty { "Tag ${uid.takeLast(4)}" }
                db.saveTag(TagInfo(uid, name, categories[catSpinner.selectedItemPosition],
                    colorHex[0], "📌", 0, "NONE", "", ""))
                db.addHistory(uid, name, "CREATE", summary)
                editingUid = uid; showScreen("EDIT")
            }
            .setNegativeButton(t("cancel")) { _, _ -> dialogOpen = false }
            .setOnCancelListener { dialogOpen = false }
            .show()
    }

    // Чтение краткого содержимого NDEF с метки
    private fun readTagSummary(tag: Tag): String {
        return try {
            val message = Ndef.get(tag)?.cachedNdefMessage ?: return ""
            message.records.joinToString(" | ") { record ->
                when {
                    record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_TEXT) -> {
                        val payload = record.payload
                        val langLen = payload[0].toInt() and 0x3F
                        String(payload, 1 + langLen, payload.size - 1 - langLen, Charsets.UTF_8)
                    }
                    record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_URI) ->
                        record.toUri()?.toString() ?: ""
                    else -> String(record.payload, Charsets.UTF_8).take(80)
                }
            }
        } catch (e: Exception) { "" }
    }

    // ---------- Построение NDEF из выбранных данных ----------
    // Возвращает null, если данные не помещаются в NTAG213
    private fun buildNdefMessage(tag: TagInfo): NdefMessage? {
        val value = tag.dataValue.trim()
        val record: NdefRecord = when (tag.dataType) {
            "TEXT" -> {
                if (value.isEmpty()) return null
                val langBytes = "en".toByteArray(Charsets.US_ASCII)
                val textBytes = value.toByteArray(Charsets.UTF_8)
                val payload = ByteArray(1 + langBytes.size + textBytes.size)
                payload[0] = langBytes.size.toByte()
                System.arraycopy(langBytes, 0, payload, 1, langBytes.size)
                System.arraycopy(textBytes, 0, payload, 1 + langBytes.size, textBytes.size)
                NdefRecord(NdefRecord.TNF_WELL_KNOWN, NdefRecord.RTD_TEXT, ByteArray(0), payload)
            }
            "URL" -> {
                if (value.isEmpty()) return null
                val url = if (value.startsWith("http://") || value.startsWith("https://")) value else "https://$value"
                NdefRecord.createUri(url)
            }
            "PHONE" -> {
                if (value.isEmpty()) return null
                NdefRecord.createUri("tel:$value")
            }
            "GEO" -> {
                if (value.isEmpty()) return null
                NdefRecord.createUri("geo:0,0?q=${URLEncoder.encode(value, "UTF-8")}")
            }
            "WIFI" -> {
                if (value.isEmpty()) return null
                NdefRecord.createMime("application/vnd.wfa.wsc", wifiPayload(value, tag.dataExtra.trim()))
            }
            "CONTACT" -> {
                if (value.isEmpty()) return null
                val vcard = "BEGIN:VCARD\nVERSION:3.0\nFN:$value\nTEL:${tag.dataExtra.trim()}\nEND:VCARD"
                NdefRecord.createMime("text/x-vcard", vcard.toByteArray(Charsets.UTF_8))
            }
            else -> return null
        }
        val message = NdefMessage(arrayOf(record))
        // TLV-обёртка занимает ещё несколько байт из 144
        return if (message.toByteArray().size <= 138) message else null
    }

    // Полезная нагрузка Wi-Fi (WSC) для NDEF
    private fun wifiPayload(ssid: String, password: String): ByteArray {
        fun tlv(type: Int, data: ByteArray): ByteArray {
            val out = ByteArray(4 + data.size)
            out[0] = (type shr 8).toByte(); out[1] = type.toByte()
            out[2] = (data.size shr 8).toByte(); out[3] = data.size.toByte()
            System.arraycopy(data, 0, out, 4, data.size)
            return out
        }
        val credential = tlv(0x1045, ssid.toByteArray(Charsets.UTF_8)) +
            tlv(0x1003, byteArrayOf(0x00, if (password.isEmpty()) 0x01 else 0x20)) + // Открытая или WPA2-PSK
            tlv(0x100F, byteArrayOf(0x00, if (password.isEmpty()) 0x01 else 0x08)) + // Без шифрования или AES
            tlv(0x1027, password.toByteArray(Charsets.UTF_8)) +
            tlv(0x1020, ByteArray(6) { 0xFF.toByte() })
        return tlv(0x100E, credential)
    }

    // Аутентификация паролем NTAG (команда PWD_AUTH 0x1B)
    private fun tryAuth(mu: MifareUltralight, pwd: ByteArray?): Boolean {
        if (pwd == null) return false
        return try {
            val response = mu.transceive(byteArrayOf(0x1B) + pwd)
            response.size >= 2 // Метка отвечает PACK из 2 байт
        } catch (e: Exception) { false }
    }
    private fun authAny(mu: MifareUltralight): Boolean =
        tryAuth(mu, masterPwdBytes()) || tryAuth(mu, prevPwdBytes())

    // Запись данных на метку по страницам (работает и на защищённых метках)
    private fun writeTagData(tag: Tag, info: TagInfo) {
        val message = buildNdefMessage(info) ?: throw Exception(t("too_big"))
        writeRawNdef(tag, message.toByteArray())
    }

    private fun eraseTagData(tag: Tag) {
        // Пустое сообщение NDEF
        writeRawNdef(tag, NdefMessage(arrayOf(NdefRecord(NdefRecord.TNF_EMPTY, ByteArray(0), ByteArray(0), ByteArray(0)))).toByteArray())
    }

    // Сырая запись Type-2 TLV начиная со страницы 4
    private fun writeRawNdef(tag: Tag, ndefBytes: ByteArray) {
        val mu = MifareUltralight.get(tag) ?: throw Exception("Not an NTAG/Ultralight tag")
        mu.connect()
        try {
            authAny(mu) // Если метка защищена — открываем её главным паролем
            // Проверяем Capability Container на странице 3; у пустых NTAG213 он уже есть
            val firstPages = mu.readPages(0)
            val cc = firstPages.copyOfRange(12, 16)
            if (cc.all { it == 0.toByte() }) {
                mu.writePage(3, byteArrayOf(0xE1.toByte(), 0x10, 0x12, 0x00)) // CC для NTAG213 (144 байта)
            }
            // TLV: 0x03, длина, данные, 0xFE; дополняем до кратности 4
            var tlv = byteArrayOf(0x03, ndefBytes.size.toByte()) + ndefBytes + byteArrayOf(0xFE.toByte())
            while (tlv.size % 4 != 0) tlv += byteArrayOf(0)
            if (tlv.size > 144) throw Exception(t("too_big"))
            var page = 4
            var offset = 0
            while (offset < tlv.size) {
                mu.writePage(page, tlv.copyOfRange(offset, offset + 4))
                page++; offset += 4
            }
        } finally { try { mu.close() } catch (e: Exception) {} }
    }

    // Включение/выключение защиты записи паролем (страницы конфигурации NTAG213: 41–44)
    private fun setProtection(tag: Tag, enable: Boolean) {
        val pwd = masterPwdBytes() ?: throw Exception(t("need_password"))
        val mu = MifareUltralight.get(tag) ?: throw Exception("Not an NTAG/Ultralight tag")
        mu.connect()
        try {
            authAny(mu) // Открываем метку, если она уже защищена
            val cfg = mu.readPages(41) // Страницы 41,42,43,44
            val cfg0 = cfg.copyOfRange(0, 4)  // MIRROR, RFUI, MIRROR_PAGE, AUTH0
            val cfg1 = cfg.copyOfRange(4, 8)  // ACCESS, RFUI, RFUI, RFUI
            if (enable) {
                // Порядок важен: сначала PWD и PACK, потом ACCESS, и AUTH0 последним
                mu.writePage(43, pwd) // PWD — 4 байта пароля
                mu.writePage(44, byteArrayOf(0, 0, 0, 0)) // PACK
                // ACCESS: PROT=0 (только запись), CFGLCK=0, AUTHLIM=0 (без лимита попыток)
                val access = (cfg1[0].toInt() and 0x18).toByte()
                mu.writePage(42, byteArrayOf(access, 0, 0, 0))
                // AUTH0 = 4: защита со страницы 4 (все пользовательские данные)
                mu.writePage(41, byteArrayOf(cfg0[0], 0, cfg0[2], 0x04))
            } else {
                // AUTH0 = 0xFF: защита выключена
                mu.writePage(41, byteArrayOf(cfg0[0], 0, cfg0[2], 0xFF.toByte()))
            }
        } finally { try { mu.close() } catch (e: Exception) {} }
    }

    // ---------- Выполнение автоматизации ----------
    private fun runPhase(tag: TagInfo, phase: String, manual: Boolean) {
        val actions = db.actions(tag.uid, phase)
        val results = mutableListOf<String>()
        var delayMs = 0L
        actions.forEach { action ->
            if (action.type == "DELAY") {
                delayMs += (action.p1.toLongOrNull() ?: 1L) * 1000L
                results.add("⏳ ${action.p1}s")
            } else {
                val at = delayMs
                handler.postDelayed({
                    val result = try { executeAction(tag, action); "✅ ${actionName(action.type)}" }
                    catch (e: Exception) { "❌ ${actionName(action.type)}: ${e.message}" }
                    synchronized(results) { results.add(result) }
                }, at)
            }
        }
        if (actions.isEmpty()) results.add(t("no_actions"))
        // Записываем итог в историю после всех действий
        handler.postDelayed({
            db.addHistory(tag.uid, tag.name, phase + if (manual) " (test)" else "", results.joinToString("\n"))
            lastScanText = "${tag.icon} ${tag.name} — $phase\n" + results.joinToString("\n")
            if (screen == "SCAN") showScreen("SCAN")
        }, delayMs + 600)
        toast("${tag.icon} ${tag.name} — $phase")
    }

    // Выполнение одного действия
    private fun executeAction(tag: TagInfo, a: ActionItem) {
        val p1 = a.p1.trim(); val p2 = a.p2.trim()
        when (a.type) {
            "OPEN_APP" -> {
                val intent = packageManager.getLaunchIntentForPackage(p1)
                    ?: throw Exception("App not found: $p1")
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            "OPEN_URL" -> {
                val url = if (p1.startsWith("http")) p1 else "https://$p1"
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            "FLASHLIGHT" -> {
                val cm = getSystemService(CameraManager::class.java)
                val id = torchCameraId ?: throw Exception("No flashlight")
                val turnOn = when (p1.lowercase()) { "on" -> true; "off" -> false; else -> !torchOn }
                cm.setTorchMode(id, turnOn); torchOn = turnOn
            }
            "VOLUME" -> {
                val am = getSystemService(AudioManager::class.java)
                val stream = when (p2.lowercase()) {
                    "ring" -> AudioManager.STREAM_RING
                    "alarm" -> AudioManager.STREAM_ALARM
                    "notification" -> AudioManager.STREAM_NOTIFICATION
                    else -> AudioManager.STREAM_MUSIC
                }
                val percent = (p1.toIntOrNull() ?: 50).coerceIn(0, 100)
                am.setStreamVolume(stream, am.getStreamMaxVolume(stream) * percent / 100, 0)
            }
            "RINGER" -> {
                val am = getSystemService(AudioManager::class.java)
                am.ringerMode = when (p1.lowercase()) {
                    "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
                    "silent" -> AudioManager.RINGER_MODE_SILENT
                    else -> AudioManager.RINGER_MODE_NORMAL
                }
            }
            "BRIGHTNESS" -> {
                if (!Settings.System.canWrite(this)) {
                    startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    throw Exception("Allow changing system settings, then scan again")
                }
                val percent = (p1.toIntOrNull() ?: 50).coerceIn(1, 100)
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 255 * percent / 100)
            }
            "MEDIA" -> {
                val am = getSystemService(AudioManager::class.java)
                val key = when (p1.lowercase()) {
                    "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                    "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                    "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
                    else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                }
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
                am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            }
            "VIBRATE" -> {
                val vibrator = getSystemService(Vibrator::class.java)
                val ms = (p1.toLongOrNull() ?: 300L).coerceIn(10, 5000)
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            }
            "TTS" -> speak(p1)
            "SAY_TIME" -> {
                val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                speak(if (lang() == "ru") "Сейчас ${fmt.format(Date())}" else "The time is ${fmt.format(Date())}")
            }
            "MESSAGE" -> toast(p1)
            "NOTIFICATION" -> {
                val nm = getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(NotificationChannel("nfc", "NFC", NotificationManager.IMPORTANCE_DEFAULT))
                val notification = android.app.Notification.Builder(this, "nfc")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(p1.ifEmpty { tag.name })
                    .setContentText(p2)
                    .setAutoCancel(true)
                    .build()
                nm.notify((System.currentTimeMillis() % 100000).toInt(), notification)
            }
            "CLIPBOARD" -> {
                val cm = getSystemService(ClipboardManager::class.java)
                cm.setPrimaryClip(ClipData.newPlainText("nfc", p1))
                toast("📋 $p1")
            }
            "CALL" -> startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$p1")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "WHATSAPP" -> {
                val number = p1.filter { it.isDigit() }
                val url = "https://wa.me/$number" + if (p2.isNotEmpty()) "?text=${URLEncoder.encode(p2, "UTF-8")}" else ""
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            "SMS" -> {
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$p1")).apply {
                    putExtra("sms_body", p2); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
            "EMAIL" -> {
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$p1")).apply {
                    putExtra(Intent.EXTRA_SUBJECT, p2); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
            "NAVIGATE" -> startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("google.navigation:q=${URLEncoder.encode(p1, "UTF-8")}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "OPEN_MAP" -> startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("geo:0,0?q=${URLEncoder.encode(p1, "UTF-8")}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "TIMER" -> {
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, p1.toIntOrNull() ?: 60)
                    putExtra(AlarmClock.EXTRA_MESSAGE, p2)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
            "ALARM" -> {
                val parts = p1.split(":")
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, parts.getOrNull(0)?.toIntOrNull() ?: 8)
                    putExtra(AlarmClock.EXTRA_MINUTES, parts.getOrNull(1)?.toIntOrNull() ?: 0)
                    putExtra(AlarmClock.EXTRA_MESSAGE, p2)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
            "SETTINGS" -> {
                val action = when (p1.lowercase()) {
                    "wifi" -> Settings.Panel.ACTION_WIFI
                    "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                    "nfc" -> Settings.Panel.ACTION_NFC
                    "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
                    "display" -> Settings.ACTION_DISPLAY_SETTINGS
                    "sound" -> Settings.ACTION_SOUND_SETTINGS
                    "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
                    "apps" -> Settings.ACTION_APPLICATION_SETTINGS
                    "volume" -> Settings.Panel.ACTION_VOLUME
                    else -> Settings.ACTION_SETTINGS
                }
                startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            "HTTP" -> {
                // Сетевой запрос в отдельном потоке, чтобы не тормозить интерфейс
                Thread {
                    try {
                        val conn = URL(p1).openConnection() as HttpURLConnection
                        conn.connectTimeout = 8000; conn.readTimeout = 8000
                        if (p2.uppercase().startsWith("POST")) {
                            conn.requestMethod = "POST"; conn.doOutput = true
                            val body = p2.substringAfter(":", "")
                            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                        }
                        val code = conn.responseCode
                        runOnUiThread { toast("HTTP $code") }
                        conn.disconnect()
                    } catch (e: Exception) {
                        runOnUiThread { toast("${t("error")}: ${e.message}") }
                    }
                }.start()
            }
            "COUNTER", "COUNTER_DEC", "COUNTER_RESET" -> {
                val prefs = getSharedPreferences("counters", MODE_PRIVATE)
                val key = "${tag.uid}:$p1"
                val current = prefs.getInt(key, 0)
                val next = when (a.type) {
                    "COUNTER" -> current + 1
                    "COUNTER_DEC" -> (current - 1).coerceAtLeast(0)
                    else -> 0
                }
                prefs.edit().putInt(key, next).apply()
                toast("🔢 $p1: $next")
            }
            "TIME_LOG" -> {
                val prefs = getSharedPreferences("timelog", MODE_PRIVATE)
                val key = "${tag.uid}:$p1"
                val startedAt = prefs.getLong(key, 0L)
                val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                if (startedAt == 0L) {
                    prefs.edit().putLong(key, System.currentTimeMillis()).apply()
                    toast("🕐 $p1 ▶ ${fmt.format(Date())}")
                } else {
                    val minutes = (System.currentTimeMillis() - startedAt) / 60000
                    prefs.edit().remove(key).apply()
                    toast("🕐 $p1 ⏹ ${fmt.format(Date())} (${minutes / 60}h ${minutes % 60}m)")
                }
            }
            "OPEN_CAMERA" -> startActivity(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "ROTATION" -> {
                if (!Settings.System.canWrite(this)) {
                    startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    throw Exception("Allow changing system settings, then scan again")
                }
                Settings.System.putInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION,
                    if (p1.lowercase() == "off") 0 else 1)
            }
            "DND" -> {
                val nm = getSystemService(NotificationManager::class.java)
                if (!nm.isNotificationPolicyAccessGranted) {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    throw Exception("Allow Do Not Disturb access, then scan again")
                }
                nm.setInterruptionFilter(
                    if (p1.lowercase() == "off") NotificationManager.INTERRUPTION_FILTER_ALL
                    else NotificationManager.INTERRUPTION_FILTER_NONE)
            }
            else -> throw Exception("Unknown action: ${a.type}")
        }
    }

    // Произношение текста на языке интерфейса
    private fun speak(text: String) {
        if (text.isEmpty()) return
        if (tts == null) {
            tts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = if (lang() == "ru") Locale("ru") else Locale.ENGLISH
                    tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nfc")
                }
            }
        } else {
            tts?.language = if (lang() == "ru") Locale("ru") else Locale.ENGLISH
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nfc")
        }
    }
}

