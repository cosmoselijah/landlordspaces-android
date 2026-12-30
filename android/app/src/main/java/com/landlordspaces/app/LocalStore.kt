package com.landlordspaces.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.concurrent.Executors

/**
 * v3.14.0: the app's own database on the phone (like WhatsApp's), in the app's private storage that no other app can read.
 * Every screen the server sends is kept here, so the app opens straight onto the last copy and works with no connection.
 * The server stays the authority: a saved copy is replaced as soon as fresh data arrives, and money screens never use it.
 * Signing out deletes everything in it.
 */
class LocalStore private constructor(c: Context) : SQLiteOpenHelper(c.applicationContext, "ls_local.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE kv (k TEXT PRIMARY KEY, v TEXT NOT NULL, size INTEGER NOT NULL, at INTEGER NOT NULL, kind TEXT NOT NULL)")
        db.execSQL("CREATE INDEX kv_at ON kv(at)")
    }
    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}

    private val io = Executors.newSingleThreadExecutor()
    private val mem = android.util.LruCache<String, String>(48)
    private val ctx = c.applicationContext

    fun get(k: String): String? {
        mem.get(k)?.let { return it }
        return try {
            readableDatabase.rawQuery("SELECT v FROM kv WHERE k=?", arrayOf(k)).use { cur -> if (cur.moveToFirst()) cur.getString(0).also { mem.put(k, it) } else null }
        } catch (e: Exception) { null }
    }

    /** Written on a background thread so screens never wait for the disk. */
    fun put(k: String, v: String) {
        mem.put(k, v)
        io.execute {
            try {
                val bytes = v.length.toLong() * 2
                writableDatabase.insertWithOnConflict("kv", null, ContentValues().apply {
                    put("k", k); put("v", v); put("size", bytes); put("at", System.currentTimeMillis()); put("kind", kindOf(k))
                }, SQLiteDatabase.CONFLICT_REPLACE)
                trim()
            } catch (e: Exception) { }
        }
    }

    fun remove(k: String) { mem.remove(k); io.execute { try { writableDatabase.delete("kv", "k=?", arrayOf(k)) } catch (e: Exception) { } } }

    fun clear(kind: String? = null) {
        mem.evictAll()
        val done = java.util.concurrent.CountDownLatch(1)
        io.execute { try { if (kind == null) writableDatabase.delete("kv", null, null) else writableDatabase.delete("kv", "kind=?", arrayOf(kind)) } catch (e: Exception) { } ; done.countDown(); try { writableDatabase.execSQL("VACUUM") } catch (e: Exception) { } }
        try { done.await(5, java.util.concurrent.TimeUnit.SECONDS) } catch (e: Exception) { }
    }

    /** Oldest copies go first once the limit chosen in Storage and data is reached. */
    private fun trim() {
        val limit = StorageSettings.dataLimit(ctx)
        val total = writableDatabase.rawQuery("SELECT COALESCE(SUM(size),0) FROM kv", null).use { it.moveToFirst(); it.getLong(0) }
        if (total <= limit) return
        var over = total - limit * 9 / 10
        writableDatabase.rawQuery("SELECT k, size FROM kv ORDER BY at ASC", null).use { cur ->
            val gone = ArrayList<String>()
            while (over > 0 && cur.moveToNext()) { gone.add(cur.getString(0)); over -= cur.getLong(1) }
            gone.forEach { writableDatabase.delete("kv", "k=?", arrayOf(it)); mem.remove(it) }
        }
    }

    class Part(val kind: String, val items: Int, val bytes: Long)
    fun usage(): List<Part> = try {
        readableDatabase.rawQuery("SELECT kind, COUNT(*), COALESCE(SUM(size),0) FROM kv GROUP BY kind ORDER BY 3 DESC", null).use { cur ->
            val out = ArrayList<Part>(); while (cur.moveToNext()) out.add(Part(cur.getString(0), cur.getInt(1), cur.getLong(2))); out
        }
    } catch (e: Exception) { emptyList() }
    fun fileBytes(): Long = ctx.getDatabasePath("ls_local.db").length() + ctx.getDatabasePath("ls_local.db-journal").length()

    companion object {
        @Volatile private var one: LocalStore? = null
        fun of(c: Context): LocalStore = one ?: synchronized(this) { one ?: LocalStore(c).also { s -> one = s; s.migrate(c) } }

        /** What the Storage and data page calls each kind of saved data. */
        val KINDS = linkedMapOf("messages" to "Messages", "properties" to "Properties and search", "saved" to "Saved properties",
            "notifications" to "Notifications", "account" to "Your account and properties", "other" to "Other")
        fun kindOf(k: String): String {
            val p = k.removePrefix("g:")
            return when {
                p.startsWith("/conversations") || p.startsWith("/messages") -> "messages"
                p.startsWith("/notifications") -> "notifications"
                p.startsWith("/saved") || p.startsWith("/favourites") || k.startsWith("sv:") -> "saved"
                p.startsWith("/listings") || p.startsWith("/listing/") || p.startsWith("/home") || p.startsWith("/search") || k.startsWith("hm:") || p.startsWith("/map") || p.startsWith("/geo") || p.startsWith("/people") -> "properties"
                p.startsWith("/me") || p.startsWith("/account") || p.startsWith("/workspace") || p.startsWith("/studio") || p.startsWith("/tenants") || p.startsWith("/referral") -> "account"
                else -> "other"
            }
        }
    }

    /** Copies kept by older versions (a small key-value file) move into the database once. */
    private fun migrate(c: Context) {
        val old = c.applicationContext.getSharedPreferences("ls_cache", Context.MODE_PRIVATE)
        if (old.all.isEmpty()) return
        old.all.forEach { (k, v) -> if (k != "idx" && v is String) put(k, v) }
        old.edit().clear().apply()
    }
}

/** Choices on the Storage and data page. */
object StorageSettings {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("ls_storage", Context.MODE_PRIVATE)
    val DATA_MB = listOf(50, 100, 250, 500)
    val PHOTO_MB = listOf(100, 250, 500, 1000)
    fun dataMb(c: Context) = p(c).getInt("data_mb", 100)
    fun photoMb(c: Context) = p(c).getInt("photo_mb", 250)
    fun dataLimit(c: Context) = dataMb(c) * 1024L * 1024L
    fun setDataMb(c: Context, v: Int) = p(c).edit().putInt("data_mb", v).apply()
    fun setPhotoMb(c: Context, v: Int) = p(c).edit().putInt("photo_mb", v).apply()
    /** "Wi-Fi only": on mobile data, photos already on the phone still show; new ones wait for Wi-Fi. */
    fun photosWifiOnly(c: Context) = p(c).getBoolean("wifi_photos", false)
    fun setPhotosWifiOnly(c: Context, v: Boolean) = p(c).edit().putBoolean("wifi_photos", v).apply()
    fun metered(c: Context): Boolean = try {
        (c.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).isActiveNetworkMetered
    } catch (e: Exception) { false }
}
