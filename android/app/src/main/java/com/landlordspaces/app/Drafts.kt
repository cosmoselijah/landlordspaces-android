package com.landlordspaces.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private val DRAFT_LOCK = Any()
private val SYNC_LOCK = Any()

/** One property listing written on the phone. It lives here, with its photos, until the server has it. */
class Draft(
    val id: String,
    var fields: JSONObject,
    var photos: MutableList<String>,
    var state: String,
    var serverId: Int,
    var uploaded: Int,
    var note: String,
    var updated: Long,
) {
    val title: String get() = fields.optString("title").ifBlank { "Untitled property" }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("f", fields).put("p", JSONArray(photos)).put("s", state)
        .put("sid", serverId).put("up", uploaded).put("n", note).put("t", updated)

    companion object {
        fun from(j: JSONObject): Draft {
            val ph = mutableListOf<String>()
            val a = j.optJSONArray("p")
            if (a != null) for (i in 0 until a.length()) ph.add(a.getString(i))
            return Draft(j.getString("id"), j.optJSONObject("f") ?: JSONObject(), ph, j.optString("s", "draft"), j.optInt("sid"), j.optInt("up"), j.optString("n"), j.optLong("t"))
        }
    }
}

/**
 * Listings written offline. States: draft (kept on the phone), queued (will be sent), sending,
 * sent (the server has it as a draft in My Listings), failed (the server refused it; the note says why).
 */
object Drafts {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("ls_drafts", Context.MODE_PRIVATE)

    private fun ids(c: Context): List<String> = (prefs(c).getString("ids", "") ?: "").split("\n").filter { it.isNotEmpty() }

    fun all(c: Context): List<Draft> = synchronized(DRAFT_LOCK) {
        val p = prefs(c)
        ids(c).mapNotNull { id ->
            try { Draft.from(JSONObject(p.getString("d:$id", "") ?: "")) } catch (e: Exception) { null }
        }.sortedByDescending { it.updated }
    }

    fun get(c: Context, id: String): Draft? = synchronized(DRAFT_LOCK) {
        try { Draft.from(JSONObject(prefs(c).getString("d:$id", "") ?: "")) } catch (e: Exception) { null }
    }

    fun save(c: Context, d: Draft) {
        synchronized(DRAFT_LOCK) {
            d.updated = System.currentTimeMillis()
            val list = ids(c).toMutableList()
            if (!list.contains(d.id)) list.add(d.id)
            prefs(c).edit().putString("d:${d.id}", d.toJson().toString()).putString("ids", list.joinToString("\n")).apply()
        }
    }

    /** Changes one draft in place (used while sending, so edits made meanwhile are not overwritten). */
    private fun update(c: Context, id: String, change: (Draft) -> Unit) {
        synchronized(DRAFT_LOCK) {
            val d = get(c, id) ?: return
            change(d)
            prefs(c).edit().putString("d:$id", d.toJson().toString()).apply()
        }
    }

    fun remove(c: Context, id: String) {
        synchronized(DRAFT_LOCK) {
            get(c, id)?.photos?.forEach { try { File(it).delete() } catch (e: Exception) { } }
            val list = ids(c).filter { it != id }
            prefs(c).edit().remove("d:$id").putString("ids", list.joinToString("\n")).apply()
        }
    }

    fun clearAll(c: Context) {
        all(c).forEach { remove(c, it.id) }
        c.applicationContext.getSharedPreferences("ls_studio", Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** How many listings are waiting to be sent. */
    fun waiting(c: Context): Int = all(c).count { it.state == "queued" || it.state == "sending" }

    /** Shrinks a picked photo (long side 1920 px, upright) and keeps a private copy; returns its path. */
    /** v3.27.0: an ownership document (photo or PDF) kept privately with the draft until it is sent. */
    fun keepDoc(c: Context, uri: Uri): String? = try {
        val mime = c.contentResolver.getType(uri) ?: ""
        val ext = when { mime == "application/pdf" -> ".pdf"; mime == "image/png" -> ".png"; mime == "image/webp" -> ".webp"; else -> ".jpg" }
        val dir = File(c.filesDir, "drafts/docs"); dir.mkdirs()
        val f = File(dir, "doc" + System.nanoTime() + "_document" + ext)
        c.contentResolver.openInputStream(uri)?.use { inp -> f.outputStream().use { inp.copyTo(it) } }
        if (f.length() in 1..(12L * 1024 * 1024)) f.path else { f.delete(); null }
    } catch (e: Exception) { null }

    // v3.30.7: every file of a draft is named cam_… (taken with the in-app camera) or gal_… (chosen from the gallery), photo or video.
    fun isVideo(path: String): Boolean = Regex("\\.(mp4|mov|3gp|webm|mkv)$", RegexOption.IGNORE_CASE).containsMatchIn(path)
    fun sourceOf(path: String): String? { val n = File(path).name; return if (n.startsWith("cam_")) "camera" else if (n.startsWith("gal_")) "gallery" else null }
    const val MAX_VIDEO_SECONDS = 300
    const val MAX_VIDEO_MB = 400

    /** Copies a video into the draft (no re-encoding: the server makes the web version). Returns the path, or an error message. */
    fun addVideo(c: Context, uri: Uri, camera: Boolean): Pair<String?, String> {
        return try {
            val cr = c.contentResolver
            val r = android.media.MediaMetadataRetriever()
            val secs = try { r.setDataSource(c, uri); (r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000 } catch (e: Exception) { 0L } finally { try { r.release() } catch (e: Exception) { } }
            if (secs > MAX_VIDEO_SECONDS + 1) return null to "Videos can be up to ${MAX_VIDEO_SECONDS / 60} minutes. Trim it and try again."
            val mime = cr.getType(uri) ?: "video/mp4"
            val ext = when { mime.contains("quicktime") -> "mov"; mime.contains("3gp") -> "3gp"; mime.contains("webm") -> "webm"; else -> "mp4" }
            val dir = File(c.filesDir, "drafts"); dir.mkdirs()
            val out = File(dir, (if (camera) "cam_" else "gal_") + UUID.randomUUID().toString() + "." + ext)
            cr.openInputStream(uri)?.use { i -> out.outputStream().use { o -> i.copyTo(o) } } ?: return null to "That video could not be opened."
            if (out.length() > MAX_VIDEO_MB * 1024L * 1024L) { out.delete(); return null to "That video is larger than $MAX_VIDEO_MB MB. Record a shorter one." }
            out.absolutePath to ""
        } catch (e: Exception) { null to "That video could not be added." }
    }

    fun addPhoto(c: Context, uri: Uri): String? = addPhoto(c, uri, false)
    fun addPhoto(c: Context, uri: Uri, camera: Boolean): String? {
        try {
            val cr = c.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            val big = maxOf(bounds.outWidth, bounds.outHeight)
            while (big / (sample * 2) >= 1920) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            var bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
            val rot = try {
                cr.openInputStream(uri)?.use { android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) } ?: 1
            } catch (e: Exception) { 1 }
            val deg = when (rot) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
            val m = Matrix()
            val scale = 1920f / maxOf(bmp.width, bmp.height)
            if (scale < 1f) m.postScale(scale, scale)
            if (deg != 0f) m.postRotate(deg)
            if (!m.isIdentity) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            val dir = File(c.filesDir, "drafts")
            dir.mkdirs()
            val out = File(dir, (if (camera) "cam_" else "gal_") + UUID.randomUUID().toString() + ".jpg")
            out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            // v3.30.7: resizing drops the photo's details, so a camera photo gets its capture time back (the server checks it is recent)
            if (camera) try {
                val now = java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
                val ex = android.media.ExifInterface(out.absolutePath)
                ex.setAttribute(android.media.ExifInterface.TAG_DATETIME_ORIGINAL, now); ex.setAttribute(android.media.ExifInterface.TAG_DATETIME, now)
                ex.setAttribute(android.media.ExifInterface.TAG_SOFTWARE, "Landlordspaces camera")
                ex.saveAttributes()
            } catch (e: Exception) { }
            return out.absolutePath
        } catch (e: Exception) {
            return null
        }
    }

    /**
     * Sends every queued listing, then its photos one by one, resuming where it stopped if the network drops.
     * Returns how many listings were completed.
     */
    /** Stop sending a property: it goes back to a draft on this phone and keeps what was already sent, so Send continues from there. */
    fun stop(c: Context, id: String) { update(c, id) { if (it.state == "queued" || it.state == "sending") it.state = "draft" } }

    /** Continue a property that was stopped or refused. */
    fun resume(c: Context, id: String) { update(c, id) { if (it.state == "draft" || it.state == "failed") { it.state = "queued"; it.note = "" } } }

    fun sync(c: Context, session: Session): Int {
        if (!session.signedIn()) return 0
        return synchronized(SYNC_LOCK) {
            var done = 0
            for (d0 in all(c).filter { it.state == "queued" || it.state == "sending" }.reversed()) {
                val id = d0.id
                update(c, id) { if (it.state != "draft") { it.state = "sending"; it.note = "" } }
                try {
                    var d = get(c, id) ?: continue
                    if (d.serverId == 0) {
                        val body = JSONObject(d.fields.toString()).apply { keys().asSequence().filter { it.startsWith("_") }.toList().forEach { remove(it) } } // documents go up separately, privately
                        val j = session.call("POST", "/listings", body)
                        update(c, id) { it.serverId = j.optInt("id") }
                        d = get(c, id) ?: continue
                    }
                    var stopped = false
                    // v3.30.35: up to three files at a time (much faster on a slow line), each with its place in the gallery; what is sent is remembered file by file
                    val first = d.sentFiles()
                    update(c, id) { x -> if (x.fields.optJSONArray("_sent") == null) x.fields.put("_sent", JSONArray(first.toList())) }
                    val todo = d.photos.withIndex().filter { it.value !in first }
                    if (todo.isNotEmpty()) {
                        val total = d.photos.size; val sid = d.serverId
                        val trouble = java.util.concurrent.atomic.AtomicReference<Exception?>(null)
                        val pool = java.util.concurrent.Executors.newFixedThreadPool(3)
                        todo.forEach { (at, path) -> pool.execute {
                            if (trouble.get() != null || get(c, id)?.state != "sending") return@execute // the member tapped "Stop", or the line dropped
                            val f = File(path); val video = isVideo(f.name)
                            try {
                                if (f.exists()) try {
                                    val src = sourceOf(f.absolutePath)
                                    if (src == null) session.upload("/listings/$sid/photos", f) // a photo kept by an older version of the app
                                    else session.uploadMedia("/listings/$sid/media", f, if (video) "videos" else "photos",
                                        if (!video) "image/jpeg" else if (f.name.endsWith(".mov")) "video/quicktime" else if (f.name.endsWith(".3gp")) "video/3gpp" else if (f.name.endsWith(".webm")) "video/webm" else "video/mp4", src, at) { n -> Up673.flying[path] = n }
                                } catch (e: ApiError) {
                                    // A photo the server refuses (damaged or too large) is skipped; connection trouble stops here.
                                    if (e.status == 401 || e.status == 429 || e.status >= 500) throw e
                                }
                                update(c, id) { x -> val s = x.fields.optJSONArray("_sent") ?: JSONArray(); s.put(path); x.fields.put("_sent", s); x.uploaded = s.length(); x.note = "Sent ${s.length()} of $total photos and videos" }
                            } catch (e: Exception) { trouble.compareAndSet(null, e) } finally { Up673.flying.remove(path) }
                        } }
                        pool.shutdown(); pool.awaitTermination(3, java.util.concurrent.TimeUnit.HOURS)
                        trouble.get()?.let { throw it }
                        d = get(c, id) ?: continue
                        if (d.state == "draft") stopped = true
                    }
                    // v3.27.0: ownership documents, one at a time; each one sent is taken off the draft
                    while (!stopped) {
                        val cur = get(c, id) ?: break
                        val list = cur.fields.optJSONArray("_docs") ?: break
                        if (list.length() == 0) break
                        val o = list.optJSONObject(0) ?: break
                        val f = File(o.optString("path"))
                        if (f.exists()) {
                            update(c, id) { it.note = "Sending ownership documents" }
                            try {
                                session.siteUpload("/api/mobile/v1/listings/${cur.serverId}/docs", "doc", f, if (f.name.endsWith(".pdf")) "application/pdf" else if (f.name.endsWith(".png")) "image/png" else "image/jpeg", o.optString("type"))
                            } catch (e: ApiError) { if (e.status == 401 || e.status == 429 || e.status >= 500) throw e }
                            try { f.delete() } catch (e: Exception) { }
                        }
                        update(c, id) { x -> val a = x.fields.optJSONArray("_docs") ?: JSONArray(); val rest = JSONArray(); for (k in 1 until a.length()) rest.put(a.get(k)); x.fields.put("_docs", rest) }
                    }
                    if (stopped || get(c, id)?.state == "draft") { update(c, id) { it.note = "Stopped. " + it.uploaded + " of " + it.photos.size + " photos sent. Tap Send to continue." }; continue }
                    // v3.30.6: "Publish now" - once the property, photos and documents are up, publish it with the website's rules.
                    var pubNote = ""; var pubIs = ""; var slug = ""
                    val want = get(c, id)?.fields?.optBoolean("_publish") == true
                    if (want) {
                        update(c, id) { it.note = "Publishing" }
                        val sid = get(c, id)?.serverId ?: 0
                        pubNote = try {
                            val r = session.call("POST", "/listings/$sid/publish", JSONObject())
                            pubIs = r.optString("status"); slug = r.optString("slug")
                            r.optString("message").ifBlank { "Your property is live." }
                        } catch (e: ApiError) {
                            if (e.status == 401 || e.status == 429 || e.status >= 500) throw e
                            pubIs = if (e.code == "nin") "nin" else "no"
                            "Your property is saved as a draft. " + (e.message ?: "Please check the property.")
                        }
                    }
                    update(c, id) { x ->
                        x.photos.forEach { try { File(it).delete() } catch (e: Exception) { } }
                        x.state = "sent"
                        x.note = pubNote
                        x.fields.remove("_publish"); x.fields.remove("_sent"); x.fields.put("_pub", pubIs).put("_slug", slug)
                    }
                    done++
                } catch (e: ApiError) {
                    if (e.status == 401 || e.status == 429 || e.status >= 500) {
                        update(c, id) { it.state = "queued" }
                        break
                    }
                    update(c, id) { it.state = "failed"; it.fields.put("_pub", if (e.code == "nin") "nin" else ""); it.note = e.message ?: "The server could not accept this property." }
                } catch (e: java.io.IOException) {
                    update(c, id) { it.state = "queued" }
                    break
                }
            }
            done
        }
    }
}

/** Sends queued properties and photos in the background, even after the app is closed. Runs when there is a connection and retries with growing waits. */
class UploadWorker(private val ctx: Context, params: androidx.work.WorkerParameters) : androidx.work.Worker(ctx, params) {
    override fun doWork(): Result {
        val session = Session(ctx)
        if (!session.signedIn()) return Result.success()
        return try {
            Drafts.sync(ctx, session)
            if (Drafts.waiting(ctx) > 0) Result.retry() else Result.success()
        } catch (e: Exception) { Result.retry() }
    }

    companion object {
        fun start(c: Context) {
            val req = androidx.work.OneTimeWorkRequest.Builder(UploadWorker::class.java)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            androidx.work.WorkManager.getInstance(c).enqueueUniqueWork("ls_uploads", androidx.work.ExistingWorkPolicy.KEEP, req)
        }
    }
}
