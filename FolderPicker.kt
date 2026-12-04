package com.projectorhome.launcher

import android.app.Activity
import android.app.AlertDialog
import android.widget.Toast
import java.io.File

/** A remote-friendly folder browser built from simple list dialogs. */
class FolderPicker(
    private val activity: Activity,
    private val kind: String,
    private val extensions: Set<String>,
    private val onPicked: (File) -> Unit
) {
    private val roots = StorageRoots.list(activity)

    fun show(start: File) {
        var dir: File? = start
        while (dir != null && !dir.isDirectory) dir = dir.parentFile
        val d = dir
        if (d == null || roots.none { d.absolutePath.startsWith(it.absolutePath) }) showRoots() else showDir(d)
    }

    private fun showRoots() {
        if (roots.isEmpty()) {
            Toast.makeText(activity, "No storage found", Toast.LENGTH_LONG).show()
            return
        }
        val names = roots.map { StorageRoots.label(it) }.toTypedArray()
        AlertDialog.Builder(activity, DIALOG_THEME)
            .setTitle("Choose storage")
            .setItems(names) { _, which -> showDir(roots[which]) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDir(dir: File) {
        val children = dir.listFiles() ?: emptyArray<File>()
        val subdirs = children
            .filter { it.isDirectory && !it.name.startsWith(".") }
            .sortedBy { it.name.lowercase() }
        val count = children.count { it.isFile && it.extension.lowercase() in extensions }

        val items = ArrayList<String>()
        items.add("✓  Use this folder  ($count $kind)")
        items.add("↑  Back")
        subdirs.forEach { items.add("▸  " + it.name) }

        AlertDialog.Builder(activity, DIALOG_THEME)
            .setTitle(dir.absolutePath)
            .setItems(items.toTypedArray()) { _, which ->
                when (which) {
                    0 -> onPicked(dir)
                    1 -> {
                        val parent = dir.parentFile
                        val isRoot = roots.any { it.absolutePath == dir.absolutePath }
                        if (parent == null || isRoot) showRoots() else showDir(parent)
                    }
                    else -> showDir(subdirs[which - 2])
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
