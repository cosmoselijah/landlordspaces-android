package com.landlordspaces.app

import android.content.Context
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest

/** Keeps saved properties readable with no connection: each one's full details and its photos are stored on the phone
 *  whenever the saved list loads online. Nothing is invented: offline, the app shows the last copy the server gave. */
object OfflineSaved {
    private const val MAX_PROPERTIES = 40
    private const val PHOTOS_EACH = 8
    @Volatile private var running = false

    /** Runs on a background thread. Safe to call often: only one copy runs at a time. */
    fun keep(ctx: Context, repo: Repo, rows: List<Listing>) {
        if (running || rows.isEmpty()) return
        running = true
        Thread {
            try {
                val loader = ctx.applicationContext.imageLoader
                val img: (String) -> Unit = { url ->
                    if (url.isNotEmpty()) loader.enqueue(ImageRequest.Builder(ctx.applicationContext).data(url).diskCachePolicy(CachePolicy.ENABLED).memoryCachePolicy(CachePolicy.DISABLED).build())
                }
                rows.take(MAX_PROPERTIES).forEach { l ->
                    img(l.cover)
                    try {
                        val d = repo.detail(l.id.toString())  // stored on the phone under the same key the detail screen reads offline
                        d.photos.take(PHOTOS_EACH).forEach(img)
                    } catch (e: Exception) { /* no connection now: the next online load tries again */ }
                }
                ctx.getSharedPreferences("ls_shell", Context.MODE_PRIVATE).edit().putLong("saved_offline_at", System.currentTimeMillis()).apply()
            } finally { running = false }
        }.start()
    }

    fun lastKept(ctx: Context): Long = ctx.getSharedPreferences("ls_shell", Context.MODE_PRIVATE).getLong("saved_offline_at", 0)
}
