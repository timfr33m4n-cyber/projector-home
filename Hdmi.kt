package com.projectorhome.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/**
 * Switching to the projector's HDMI input. Two ways:
 *  1. Android TV's input system: ask which inputs exist and open one ("passthrough" input).
 *  2. The maker's own HDMI app, opened directly, like the old launcher does.
 * Whatever works is remembered. Hold OK (or Menu) on the tile to choose again.
 */
object Hdmi {

    /** One way of getting to HDMI. */
    class Route(val id: String, val label: String, val detail: String, val intent: Intent, val score: Int)

    private const val PREF = "hdmi_route"

    private fun prefs(context: Context) = context.getSharedPreferences("hdmi", Context.MODE_PRIVATE)

    // ---------- Finding routes ----------

    private fun typeName(type: Int): String = when (type) {
        TvInputInfo.TYPE_HDMI -> "HDMI"
        TvInputInfo.TYPE_COMPONENT -> "Component"
        TvInputInfo.TYPE_COMPOSITE -> "AV"
        TvInputInfo.TYPE_SVIDEO -> "S-Video"
        TvInputInfo.TYPE_SCART -> "SCART"
        TvInputInfo.TYPE_VGA -> "VGA"
        TvInputInfo.TYPE_DVI -> "DVI"
        TvInputInfo.TYPE_DISPLAY_PORT -> "DisplayPort"
        TvInputInfo.TYPE_TUNER -> "Tuner"
        else -> "Other ($type)"
    }

    private fun tvInputs(context: Context): List<TvInputInfo> = try {
        val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        manager?.tvInputList ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    /** Way 1: the inputs Android TV knows about (HDMI first). */
    private fun inputRoutes(context: Context): List<Route> =
        tvInputs(context).filter { it.isPassthroughInput }.map { info ->
            val label = try {
                info.loadLabel(context).toString()
            } catch (e: Exception) {
                typeName(info.type)
            }
            val intent = Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(info.id))
            val score = if (info.type == TvInputInfo.TYPE_HDMI) 20 else 5
            Route("input:" + info.id, "$label (switch input)", typeName(info.type) + " · " + info.id, intent, score)
        }.sortedByDescending { it.score }

    private fun scoreName(name: String): Int {
        val n = name.lowercase()
        var score = 0
        if (n.contains("hdmi")) score += 10
        if (n.contains("tvsource") || n.contains("inputsource") || n.contains("sourceinput") || n.contains("signalsource")) score += 6
        else if (n.contains("source")) score += 3
        if (n.contains("tvinput") || n.contains("inputselect") || n.contains("switchinput")) score += 3
        if (n.contains("livetv") || n.contains("tvplayer") || n.contains("tv.player")) score += 2
        return score
    }

    /** Way 2: apps on the projector whose screens look like an HDMI / source switcher. */
    private fun appRoutes(context: Context): List<Route> {
        val pm = context.packageManager
        val out = ArrayList<Route>()
        val packages = try {
            pm.getInstalledPackages(0)
        } catch (e: Exception) {
            emptyList()
        }
        for (pkgInfo in packages) {
            val pkg = pkgInfo.packageName
            if (pkg == context.packageName) continue
            val full = try {
                pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
            } catch (e: Exception) {
                null
            } ?: continue
            val appLabel = try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg
            }
            for (a in full.activities ?: continue) {
                if (!a.exported || !a.enabled) continue
                if (a.permission != null) continue
                val score = scoreName(a.name) + scoreName(pkg) / 2
                if (score < 3) continue
                val intent = Intent(Intent.ACTION_MAIN)
                intent.component = ComponentName(pkg, a.name)
                val activityLabel = try {
                    a.loadLabel(pm).toString()
                } catch (e: Exception) {
                    a.name.substringAfterLast('.')
                }
                out.add(Route("app:$pkg/" + a.name, "$appLabel: $activityLabel", a.name, intent, score))
            }
        }
        return out.sortedByDescending { it.score }.take(12)
    }

    // ---------- Opening ----------

    private fun start(activity: Activity, route: Route): Boolean = try {
        val intent = Intent(route.intent)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(intent)
        true
    } catch (e: Exception) {
        false
    }

    /** The tile: go straight to HDMI, using what worked last time. */
    fun open(activity: Activity) {
        val saved = prefs(activity).getString(PREF, null)
        Thread {
            val inputs = inputRoutes(activity)
            val apps = appRoutes(activity)
            Handler(Looper.getMainLooper()).post {
                if (activity.isFinishing) return@post
                val all = inputs + apps
                val remembered = all.firstOrNull { it.id == saved }
                if (remembered != null && start(activity, remembered)) return@post

                val hdmiInputs = inputs.filter { it.score >= 20 }
                val best = when {
                    hdmiInputs.size == 1 -> hdmiInputs[0]
                    hdmiInputs.isEmpty() && inputs.size == 1 -> inputs[0]
                    inputs.isEmpty() && apps.isNotEmpty() && apps[0].score >= 10 &&
                        (apps.size == 1 || apps[1].score < apps[0].score) -> apps[0]
                    else -> null
                }
                if (best != null && start(activity, best)) {
                    prefs(activity).edit().putString(PREF, best.id).apply()
                    Toast.makeText(activity, "Switching to HDMI. Not right? Hold OK on the HDMI tile to choose.", Toast.LENGTH_LONG).show()
                    return@post
                }
                showChooser(activity, inputs, apps)
            }
        }.start()
    }

    /** Hold OK / Menu on the tile: pick the way to HDMI yourself. */
    fun choose(activity: Activity) {
        Toast.makeText(activity, "Looking for HDMI…", Toast.LENGTH_SHORT).show()
        Thread {
            val inputs = inputRoutes(activity)
            val apps = appRoutes(activity)
            Handler(Looper.getMainLooper()).post {
                if (!activity.isFinishing) showChooser(activity, inputs, apps)
            }
        }.start()
    }

    private fun showChooser(activity: Activity, inputs: List<Route>, apps: List<Route>) {
        val routes = inputs + apps
        val saved = prefs(activity).getString(PREF, null)
        val labels = ArrayList<String>()
        for (r in routes) labels.add(r.label + (if (r.id == saved) "   ✓" else ""))
        labels.add("What the projector reports…")
        val builder = AlertDialog.Builder(activity, DIALOG_THEME)
            .setTitle(if (routes.isEmpty()) "No HDMI found" else "Choose how to open HDMI")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which < routes.size) {
                    val route = routes[which]
                    if (start(activity, route)) {
                        prefs(activity).edit().putString(PREF, route.id).apply()
                    } else {
                        Toast.makeText(activity, "That didn't open. Try another.", Toast.LENGTH_LONG).show()
                    }
                } else {
                    showReport(activity, inputs, apps)
                }
            }
        if (saved != null) {
            builder.setNegativeButton("Forget choice") { _, _ -> prefs(activity).edit().remove(PREF).apply() }
        }
        builder.show()
    }

    /** Everything we found, so Bimmy can send it to Claude if HDMI won't open. */
    private fun showReport(activity: Activity, inputs: List<Route>, apps: List<Route>) {
        val sb = StringBuilder()
        sb.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
            .append(" · Android ").append(Build.VERSION.RELEASE).append("\n\n")
        val all = tvInputs(activity)
        sb.append("TV inputs (").append(all.size).append("):\n")
        if (all.isEmpty()) sb.append("  none reported\n")
        for (info in all) {
            sb.append("  • ").append(typeName(info.type))
                .append(if (info.isPassthroughInput) " (passthrough)" else "")
                .append("\n    ").append(info.id).append("\n")
        }
        val handlers = inputs.firstOrNull()?.let { route ->
            try {
                activity.packageManager.queryIntentActivities(route.intent, 0).map { it.activityInfo.packageName + "/" + it.activityInfo.name }
            } catch (e: Exception) {
                emptyList()
            }
        } ?: emptyList()
        if (handlers.isNotEmpty()) {
            sb.append("\nOpened by:\n")
            for (h in handlers) sb.append("  • ").append(h).append("\n")
        }
        sb.append("\nPossible HDMI apps (").append(apps.size).append("):\n")
        if (apps.isEmpty()) sb.append("  none found\n")
        for (r in apps) sb.append("  • ").append(r.label).append("\n    ").append(r.detail).append("\n")
        AlertDialog.Builder(activity, DIALOG_THEME)
            .setTitle("HDMI: what the projector reports")
            .setMessage(sb.toString())
            .setPositiveButton("OK", null)
            .show()
    }
}
