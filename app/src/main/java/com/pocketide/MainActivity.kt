package com.pocketide

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.documentfile.provider.DocumentFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var rootDoc: DocumentFile? = null
    private var rootFile: File? = null
    private var total = 0
    private val limit = 3_000_000
    private val skipDirs = setOf("node_modules", "build", "__pycache__", "venv")
    private val binExt = setOf("png", "jpg", "jpeg", "gif", "webp", "mp3", "mp4", "mkv", "avi", "zip", "7z", "gz",
        "apk", "jar", "so", "class", "dex", "pdf", "ttf", "woff", "woff2", "ico", "exe", "dll")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = true
        @Suppress("DEPRECATION")
        web.settings.allowUniversalAccessFromFileURLs = true
        web.webChromeClient = WebChromeClient()
        web.addJavascriptInterface(Bridge(), "Android")
        web.loadUrl("file:///android_asset/index.html")
    }

    private fun isBin(n: String) = n.substringAfterLast('.', "").lowercase() in binExt

    private fun send(name: String, files: JSONObject) {
        val out = JSONObject()
        out.put("name", name)
        out.put("files", files)
        out.put("truncated", total >= limit)
        val js = "window.onFolder(" + JSONObject.quote(out.toString()) + ")"
        runOnUiThread { web.evaluateJavascript(js, null) }
    }

    inner class Bridge {
        @JavascriptInterface
        fun hasAllFiles(): Boolean {
            return if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
            else checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

        @JavascriptInterface
        fun requestAllFiles() {
            runOnUiThread {
                if (Build.VERSION.SDK_INT >= 30) {
                    try {
                        startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:$packageName")))
                    } catch (e: Exception) {
                        startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                } else {
                    requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE), 2)
                }
            }
        }

        @JavascriptInterface
        fun listDir(path: String): String {
            val out = JSONObject()
            val list = File(path).listFiles()
            out.put("ok", list != null)
            val arr = JSONArray()
            list?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))?.forEach {
                if (!it.name.startsWith(".")) arr.put(JSONObject().put("n", it.name).put("d", it.isDirectory))
            }
            out.put("items", arr)
            return out.toString()
        }

        @JavascriptInterface
        fun openPath(path: String) {
            Thread {
                val r = File(path)
                rootFile = r
                rootDoc = null
                total = 0
                val files = JSONObject()
                walkFile(r, "", files)
                send(r.name.ifEmpty { "storage" }, files)
            }.start()
        }

        @JavascriptInterface
        fun pickFolder() {
            runOnUiThread {
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                startActivityForResult(i, 1)
            }
        }

        @JavascriptInterface
        fun saveFile(path: String, text: String): Boolean {
            val rf = rootFile
            if (rf != null) {
                return try {
                    val f = File(rf, path)
                    f.parentFile?.mkdirs()
                    f.writeText(text)
                    true
                } catch (e: Exception) {
                    false
                }
            }
            var d = rootDoc ?: return false
            val parts = path.split("/")
            for (k in 0 until parts.size - 1) d = d.findFile(parts[k]) ?: return false
            val f = d.findFile(parts.last()) ?: d.createFile("application/octet-stream", parts.last()) ?: return false
            return try {
                contentResolver.openOutputStream(f.uri, "wt")?.use { it.write(text.toByteArray()) }
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != 1 || resultCode != RESULT_OK || uri == null) return
        try {
            contentResolver.takePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (e: Exception) { }
        Thread {
            val r = DocumentFile.fromTreeUri(this, uri) ?: return@Thread
            rootDoc = r
            rootFile = null
            total = 0
            val files = JSONObject()
            walkDoc(r, "", files)
            send(r.name ?: "folder", files)
        }.start()
    }

    private fun walkFile(d: File, prefix: String, out: JSONObject) {
        val list = d.listFiles() ?: return
        for (f in list) {
            val n = f.name
            if (f.isDirectory) {
                if (n !in skipDirs && !n.startsWith(".")) walkFile(f, "$prefix$n/", out)
            } else if (total < limit && f.length() < 300_000 && !isBin(n)) {
                try {
                    val t = f.readText()
                    if (!t.contains('\u0000')) {
                        out.put("$prefix$n", t)
                        total += t.length
                    }
                } catch (e: Exception) { }
            }
        }
    }

    private fun walkDoc(d: DocumentFile, prefix: String, out: JSONObject) {
        for (f in d.listFiles()) {
            val n = f.name ?: continue
            if (f.isDirectory) {
                if (n !in skipDirs && !n.startsWith(".")) walkDoc(f, "$prefix$n/", out)
            } else if (total < limit && f.length() < 300_000 && !isBin(n)) {
                try {
                    val t = contentResolver.openInputStream(f.uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    if (t != null && !t.contains('\u0000')) {
                        out.put("$prefix$n", t)
                        total += t.length
                    }
                } catch (e: Exception) { }
            }
        }
    }
}
