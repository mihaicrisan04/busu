package com.mihaicrisan.busucluj

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * What every home screen icon opens (BUSU-60): it brings Busu's task forward, or
 * starts it, and finishes without drawing. The task is then MainActivity's own,
 * so switching the icon, which turns the tapped launcher entry off, leaves it running.
 */
class LauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
