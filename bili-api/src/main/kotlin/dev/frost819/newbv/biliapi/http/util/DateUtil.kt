package dev.frost819.newbv.biliapi.http.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** 将秒或毫秒级投稿时间格式化为卡片文案。一周内显示相对时间，更早显示本地日期。 */
fun Long.toSmartDate(
    timeZone: TimeZone = TimeZone.getDefault(),
    nowMillis: Long = System.currentTimeMillis(),
): String? {
    if (this <= 0) return null
    val timeMillis = if (this < 10_000_000_000L) this * 1000L else this
    val elapsed = nowMillis - timeMillis
    if (elapsed >= 0) {
        when {
            elapsed < 60_000L -> return "刚刚"
            elapsed < 3_600_000L -> return "${elapsed / 60_000L}分钟前"
            elapsed < 86_400_000L -> return "${elapsed / 3_600_000L}小时前"
            elapsed < 7 * 86_400_000L -> return "${elapsed / 86_400_000L}天前"
        }
    }
    val date = Calendar.getInstance(timeZone).apply { timeInMillis = timeMillis }
    val today = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
    val pattern = if (date.get(Calendar.YEAR) == today.get(Calendar.YEAR)) "M月d日" else "yyyy年M月d日"
    return SimpleDateFormat(pattern, Locale.CHINESE).apply { this.timeZone = timeZone }.format(date.time)
}

/** 格式化秒级稿件发布时间，缺失时返回 null。 */
val Int.smartDate: String?
    get() = this.toLong().toSmartDate()
