package com.projectorhome.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable

class AppEntry(
    val key: String,
    val label: String,
    val component: ComponentName,
    val banner: Drawable?,
    val icon: Drawable?
)

object AppLoader {
    /** Every launchable app. TV apps come first so their wide banners are used. */
    fun load(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val found = LinkedHashMap<String, AppEntry>()
        for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            val results: List<ResolveInfo> = try {
                pm.queryIntentActivities(intent, 0)
            } catch (e: Exception) {
                emptyList()
            }
            for (ri in results) {
                val ai = ri.activityInfo ?: continue
                val pkg = ai.packageName
                if (pkg == context.packageName || found.containsKey(pkg)) continue
                val banner: Drawable? = try {
                    ai.loadBanner(pm) ?: ai.applicationInfo.loadBanner(pm)
                } catch (e: Exception) {
                    null
                }
                val icon: Drawable? = try { ri.loadIcon(pm) } catch (e: Exception) { null }
                val label = try { ri.loadLabel(pm).toString() } catch (e: Exception) { pkg }
                found[pkg] = AppEntry(pkg, label, ComponentName(pkg, ai.name), banner, icon)
            }
        }
        return found.values.sortedBy { it.label.lowercase() }
    }
}
