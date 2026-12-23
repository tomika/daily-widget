package com.tomika.dailywidget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import java.text.Collator

/** The apps that the launcher lists; the queries element of the manifest makes them visible. */
internal object InstalledApps {
    class App(val component: ComponentName, val label: String, val icon: Drawable? = null)

    fun all(context: Context): List<App> {
        val manager = context.packageManager
        val collator = Collator.getInstance(context.resources.configuration.locales[0])
        return manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map {
            App(ComponentName(it.activityInfo.packageName, it.activityInfo.name), it.loadLabel(manager).toString(), it.loadIcon(manager))
        }.filter { it.component.packageName != context.packageName }.sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    /** Null when [name] is blank or belongs to an app that was removed. */
    fun find(context: Context, name: String): App? {
        val component = ComponentName.unflattenFromString(name) ?: return null
        val manager = context.packageManager
        return try {
            App(component, manager.getActivityInfo(component, 0).loadLabel(manager).toString())
        } catch (_: PackageManager.NameNotFoundException) { null }
    }
}
