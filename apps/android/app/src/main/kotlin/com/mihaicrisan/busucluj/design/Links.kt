package com.mihaicrisan.busucluj.design

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Opens [url] in whatever handles it; nothing happens when no app does. */
internal fun Context.openUrl(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
