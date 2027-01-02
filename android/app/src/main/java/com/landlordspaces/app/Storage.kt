package com.landlordspaces.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.disk.DiskCache
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data object StorageRoute : Screen

/** v3.14.0: phone storage, like WhatsApp: photos are kept in the app's own folder, up to the size chosen in Storage and data. */
object PhoneStorage {
    fun photoDir(c: Context) = java.io.File(c.cacheDir, "image_cache")

    /** The one image loader every photo in the app uses. Set up once, when the app starts. */
    fun install(c: Context) {
        val app = c.applicationContext
        letGo(app)
        coil.Coil.setImageLoader {
            ImageLoader.Builder(app)
                .memoryCache { MemoryCache.Builder(app).maxSizePercent(0.20).build() }
                .diskCache { DiskCache.Builder().directory(photoDir(app)).maxSizeBytes(StorageSettings.photoMb(app) * 1024L * 1024L).build() }
                .okHttpClient {
                    okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
                        // "Photos on Wi-Fi only": on mobile data a photo that is not on the phone yet waits for Wi-Fi.
                        if (StorageSettings.photosWifiOnly(app) && StorageSettings.metered(app))
                            okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(504).message("Waiting for Wi-Fi")
                                .body(okhttp3.ResponseBody.create(null, ByteArray(0))).build()
                        else chain.proceed(chain.request())
                    }.build()
                }
                .respectCacheHeaders(false)
                .build()
        }
    }

    private var watching = false
    /** v3.40.0: when the app leaves the screen, the photos held in memory are let go. They come back from the phone's own storage, not from the internet. */
    private fun letGo(app: Context) {
        if (watching) return
        watching = true
        app.registerComponentCallbacks(object : android.content.ComponentCallbacks2 {
            override fun onConfigurationChanged(c: android.content.res.Configuration) {}
            @Deprecated("Deprecated in Java") override fun onLowMemory() { free() }
            override fun onTrimMemory(level: Int) { if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) free() }
            private fun free() { runCatching { app.imageLoader.memoryCache?.clear() } }
        })
    }

    fun photoBytes(c: Context): Long = try { c.applicationContext.imageLoader.diskCache?.size ?: 0L } catch (e: Exception) { 0L }
    fun clearPhotos(c: Context) { try { c.applicationContext.imageLoader.diskCache?.clear(); c.applicationContext.imageLoader.memoryCache?.clear() } catch (e: Exception) { } }

    /** Saves a property photo to the phone's gallery, in Pictures/Landlordspaces. Android 10+ needs no permission for this. */
    suspend fun savePhoto(c: Context, url: String, name: String): String = withContext(Dispatchers.IO) {
        val r = c.applicationContext.imageLoader.execute(ImageRequest.Builder(c).data(url).allowHardware(false).build())
        val bmp = ((r as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return@withContext "The photo could not be loaded. Try again when you are online."
        val file = name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().take(60).ifEmpty { "Landlordspaces" } + " " + System.currentTimeMillis() / 1000 + ".jpg"
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val v = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, file); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Landlordspaces"); put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return@withContext "The photo could not be saved."
                c.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                c.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            } else {
                // Android 8 and 9: the gallery folder needs the storage permission, which this app does not ask for, so keep it in the app's own Pictures folder.
                val dir = java.io.File(c.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Landlordspaces").apply { mkdirs() }
                java.io.FileOutputStream(java.io.File(dir, file)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                return@withContext "Saved in the app's Pictures folder"
            }
            "Saved to your gallery: Pictures/Landlordspaces"
        } catch (e: Exception) { "The photo could not be saved." }
    }
}

private fun mb(b: Long): String = when {
    b >= 1024L * 1024 * 1024 -> "%.1f GB".format(b / 1073741824.0)
    b >= 1024L * 1024 -> "%.1f MB".format(b / 1048576.0)
    b >= 1024 -> "%.0f KB".format(b / 1024.0)
    else -> "$b B"
}

/** Storage and data: what the app keeps on this phone, and the choices that control it. */
@Composable
fun StorageScreen(repo: Repo, onBack: () -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var parts by remember { mutableStateOf<List<LocalStore.Part>>(emptyList()) }
    var photos by remember { mutableLongStateOf(0L) }
    var dbFile by remember { mutableLongStateOf(0L) }
    var dataMb by remember { mutableIntStateOf(StorageSettings.dataMb(ctx)) }
    var photoMb by remember { mutableIntStateOf(StorageSettings.photoMb(ctx)) }
    var wifi by remember { mutableStateOf(StorageSettings.photosWifiOnly(ctx)) }
    var pending by remember { mutableIntStateOf(repo.session.pending()) }
    var notice by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    LaunchedEffect(tick) {
        withContext(Dispatchers.IO) { val s = LocalStore.of(ctx); parts = s.usage(); dbFile = s.fileBytes(); photos = PhoneStorage.photoBytes(ctx) }
        pending = repo.session.pending()
    }
    val dataTotal = parts.sumOf { it.bytes }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle("Storage and data", "What Landlordspaces keeps on this phone", onBack) }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text("On this phone", fontSize = 12.sp, color = Glass.Text2)
                    Text(mb(maxOf(dataTotal, dbFile) + photos), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
                    val total = (maxOf(dataTotal, dbFile) + photos).coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFE5ECEA))) {
                        Box(Modifier.weight(maxOf(0.001f, maxOf(dataTotal, dbFile).toFloat() / total)).fillMaxHeight().background(Brand.Primary))
                        Box(Modifier.weight(maxOf(0.001f, photos.toFloat() / total)).fillMaxHeight().background(Color(0xFFF59E0B)))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Legend(Brand.Primary, "Saved data " + mb(maxOf(dataTotal, dbFile))); Legend(Color(0xFFF59E0B), "Photos " + mb(photos))
                    }
                    Text("Kept in the app's own storage, which other apps cannot read. Signing out deletes your saved data (photos of public properties stay until you clear them). Your wallet, payments and balances are never shown from a saved copy: they always come live from Landlordspaces.", fontSize = 12.5.sp, color = Glass.Text2, lineHeight = 18.sp)
                }
            }
            if (notice.isNotEmpty()) item { SolidPanel(Modifier.fillMaxWidth(), 12.dp) { Text(notice, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold) } }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text("Saved data", fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 16.sp)
                    Text("Opens instantly and works with no connection.", fontSize = 12.5.sp, color = Glass.Text2)
                    if (parts.isEmpty()) Text("Nothing saved yet. Screens you open are kept here.", fontSize = 13.sp, color = Glass.Text2)
                    parts.forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(LocalStore.KINDS[p.kind] ?: p.kind, color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text("${p.items} saved · ${mb(p.bytes)}", color = Glass.Text2, fontSize = 12.sp)
                            }
                            TextButton({ ask = ("Clear saved ${(LocalStore.KINDS[p.kind] ?: p.kind).lowercase()}? They download again next time you open them." to {
                                scope.launch { withContext(Dispatchers.IO) { LocalStore.of(ctx).clear(p.kind) }; notice = "Cleared " + (LocalStore.KINDS[p.kind] ?: p.kind).lowercase() + "."; tick++ } }) }) { Text("Clear", color = Brand.Danger) }
                        }
                    }
                    Text("Keep up to", fontSize = 13.sp, color = Glass.Text2, modifier = Modifier.padding(top = 6.dp))
                    Choice(StorageSettings.DATA_MB, dataMb) { v -> dataMb = v; StorageSettings.setDataMb(ctx, v); notice = "Saved data will be kept up to ${v} MB. The oldest copies go first." }
                }
            }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text("Photos", fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 16.sp)
                    Text("Property photos you have seen are kept so they show at once and use no data the second time. ${mb(photos)} now.", fontSize = 12.5.sp, color = Glass.Text2)
                    Text("Keep up to", fontSize = 13.sp, color = Glass.Text2, modifier = Modifier.padding(top = 6.dp))
                    Choice(StorageSettings.PHOTO_MB, photoMb) { v -> photoMb = v; StorageSettings.setPhotoMb(ctx, v); notice = "Photos will be kept up to ${if (v >= 1000) "1 GB" else "$v MB"} from the next time the app starts." }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Download photos on Wi-Fi only", color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("On mobile data, photos already on the phone still show; new ones wait for Wi-Fi.", fontSize = 12.sp, color = Glass.Text2)
                        }
                        Switch(wifi, { wifi = it; StorageSettings.setPhotosWifiOnly(ctx, it) })
                    }
                    OutlinedButton({ ask = ("Clear ${mb(photos)} of saved photos? They download again when you see them." to { PhoneStorage.clearPhotos(ctx); notice = "Saved photos cleared."; tick++ }) }, Modifier.fillMaxWidth()) { Text("Clear saved photos") }
                }
            }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text("Saved to your phone", fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 16.sp)
                    Text("Receipts and statements you download go to Downloads. Property photos you save go to Pictures/Landlordspaces in your gallery. These stay on the phone even if you sign out or remove the app.", fontSize = 12.5.sp, color = Glass.Text2, lineHeight = 18.sp)
                }
            }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text("Waiting to send", fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 16.sp)
                    Text(if (pending == 0) "Nothing waiting. Messages and saves made offline are sent automatically when you are back online." else "$pending action${if (pending == 1) "" else "s"} made offline will be sent when you are back online.", fontSize = 12.5.sp, color = Glass.Text2)
                    if (pending > 0) PrimaryButton("Send now", { scope.launch { val n = withContext(Dispatchers.IO) { repo.session.flush() }; notice = if (n > 0) "Sent $n." else "Still no connection. They will be sent automatically."; tick++ } }, Modifier.fillMaxWidth())
                }
            }
            item {
                TextButton({ ask = ("Clear everything the app keeps on this phone? You stay signed in, and anything waiting to send is kept." to {
                    scope.launch { withContext(Dispatchers.IO) { LocalStore.of(ctx).clear() }; PhoneStorage.clearPhotos(ctx); notice = "Everything saved on this phone was cleared."; tick++ } }) }, Modifier.fillMaxWidth()) {
                    Text("Clear all saved data and photos", color = Brand.Danger, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    ask?.let { (q, go) ->
        GlassAction(q.substringBefore("?") + (if (q.contains("?")) "?" else ""), q.substringAfter("?", "").trim(), "Clear", { ask = null; go() }, { ask = null }, danger = true)
    }
}

@Composable
private fun Legend(c: Color, t: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c)); Text(t, fontSize = 12.sp, color = Brand.Ink)
}

@Composable
private fun Choice(opts: List<Int>, now: Int, pick: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    opts.forEach { v ->
        val on = v == now
        Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Brand.Primary else Color(0xFFF0F4F3)).clickable { pick(v) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(if (v >= 1000) "1 GB" else "$v MB", color = if (on) Color.White else Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
    }
}
