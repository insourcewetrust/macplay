package app.declic

import app.declic.data.Day
import app.declic.data.Store
import app.declic.logic.Policy
import app.declic.model.AppCategory
import app.declic.model.AppLimit
import app.declic.model.AppState
import app.declic.model.Program
import java.time.LocalDate

const val CHROME = "com.android.chrome"
const val WHATSAPP = "com.whatsapp"
const val GPS = "com.waze"
const val TIKTOK = "com.zhiliaoapp.musically"
const val HOUR = 3_600_000L
const val DAY = 24 * HOUR

fun day(y: Int, m: Int, d: Int): Long = LocalDate.of(y, m, d).toEpochDay()

fun fakeCategories() {
    Policy.categoryOf = {
        when (it) {
            CHROME -> AppCategory.NAVIGATEUR
            WHATSAPP -> AppCategory.MESSAGERIE
            GPS -> AppCategory.NAVIGATION
            else -> AppCategory.SOCIAL
        }
    }
}

fun load(s: AppState) = Store.update { s.copy(today = s.today.copy(epochDay = Day.today())) }

fun tiktok(start: Int? = 25, final: Int? = 10, weekly: Double? = 6.0, monthly: Double? = 25.0) =
    AppLimit(TIKTOK, "TikTok", AppCategory.SOCIAL, startDaily = start, finalDaily = final, weeklyDays = weekly, monthlyDays = monthly)

fun program(start: Long, step: Int = 0, steps: Int = 6, base: Int = 145, target: Int = 90) =
    Program(start, base, target, steps, stepIndex = step, stepStartEpochDay = start + step * 7)
