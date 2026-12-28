package com.spendember.app.backup

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import com.spendember.app.MainActivity
import kotlin.system.exitProcess

private const val PID = "pid"

/** Ends the app and opens it again, so that nothing still holds the database that was open. */
fun restartApp(context: Context) {
    context.startActivity(
        Intent(context, RestartActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(PID, Process.myPid()),
    )
}

/** Runs in a process of its own, which outlives the app's long enough to start it again. */
class RestartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Process.killProcess(intent.getIntExtra(PID, 0))
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        finish()
        exitProcess(0)
    }
}
