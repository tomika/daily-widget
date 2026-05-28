package com.tomika.dailywidget

import android.content.Context
import java.time.LocalDate

object NameDayProvider {
    val defaultNames = mapOf(
        "01-01" to "Fruzsina",
        "02-14" to "Bálint, Valentin",
        "03-15" to "Kristóf",
        "05-28" to "Emil, Csanád",
        "08-20" to "István",
        "10-23" to "Gyöngyi",
        "12-24" to "Ádám, Éva",
        "12-31" to "Szilveszter"
    )

    fun getNameDay(context: Context, date: LocalDate): String {
        val key = "%02d-%02d".format(date.monthValue, date.dayOfMonth)
        val names = NameDayStore.load(context)
        return names[key] ?: "Nincs névnap adat"
    }
}
