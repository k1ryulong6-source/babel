package com.babel.tower

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.babel.tower.data.Backup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * 备份 / 恢复学习记录, from the menu of the app's icon on the home screen (long press; see res/xml/shortcuts.xml).
 * It has no page of its own, only the system's file picker and a question before anything is replaced.
 */
class BackupActivity : ComponentActivity() {
    private val backup by lazy { Backup(this) }
    private val save = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { if (it == null) finish() else write(it) }
    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { if (it == null) finish() else read(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        if (intent.action == RESTORE) pick.launch(arrayOf("application/zip", "application/octet-stream")) else save.launch("巴别塔学习记录-${LocalDate.now()}.zip")
    }

    private fun write(to: Uri) = job("没能备份，请换个位置再试一次。") {
        val i = withContext(Dispatchers.IO) { backup.write(contentResolver.openOutputStream(to, "wt")!!) }
        tell("备份好了：学过 ${i.lessons} 课，${i.words} 个词。")
        finish()
    }

    private fun read(from: Uri) = job("这个文件不是巴别塔的备份，或者已经损坏。现在的记录没有动。") {
        val (now, file) = withContext(Dispatchers.IO) { backup.here() to backup.open(contentResolver.openInputStream(from)!!) }
        AlertDialog.Builder(this).setTitle("用备份替换现在的学习记录？")
            .setMessage("备份（${file.info.day}）：学过 ${file.info.lessons} 课，${file.info.words} 个词。\n现在：学过 ${now.lessons} 课，${now.words} 个词。\n\n替换以后，现在的记录就不在了。")
            .setPositiveButton("替换") { _, _ -> job("没能恢复，请再试一次。") {
                withContext(Dispatchers.IO) { file.restore() }
                tell("恢复好了。")
                startActivity(packageManager.getLaunchIntentForPackage(packageName))
                finish()
            } }
            .setNegativeButton("不换") { _, _ -> file.close(); finish() }
            .setOnCancelListener { file.close(); finish() }
            .show()
    }

    private fun job(trouble: String, block: suspend () -> Unit) = lifecycleScope.launch {
        try { block() } catch (e: Exception) { Log.e("babel", "backup", e); tell(trouble); finish() }
    }

    private fun tell(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()

    companion object { const val BACKUP = "com.babel.tower.BACKUP"; const val RESTORE = "com.babel.tower.RESTORE" }
}
