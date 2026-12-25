package com.landlordspaces.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** v3.30.7: up to two videos per listing (the website's own limit is set by the admin; the server has the last word). */
const val MAX_VIDEOS = 2

/** The phone's video camera, limited to the longest video a listing may have. */
class RecordVideo : ActivityResultContracts.CaptureVideo() {
    override fun createIntent(context: Context, input: Uri): Intent =
        super.createIntent(context, input).putExtra(MediaStore.EXTRA_DURATION_LIMIT, Drafts.MAX_VIDEO_SECONDS).putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1)
}

private val Teal = Color(0xFF0F766E)
private val TealDeep = Color(0xFF0B4F4A)
private val Gold = Color(0xFFD9A521)

/**
 * v3.30.7: the Photos & videos step. Four big buttons (take a photo, record a video, upload photos, upload videos), one line that says
 * what goes live at once (the in-app camera) and what gets a quick check (the gallery), and the media in a grid: cover first, camera or
 * gallery on every tile, videos with their length. Tap a tile to make it the cover; the × removes it.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun MediaStep(
    media: List<String>, busy: Boolean, photos: Int, videos: Int,
    onCamera: () -> Unit, onRecord: () -> Unit, onPhotos: () -> Unit, onVideos: () -> Unit,
    onRemove: (String) -> Unit, onCover: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // header
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(TealDeep, Teal))).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Show your property", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            Text("Bright photos of every room and a short walk-through video get the most enquiries.", color = Color.White.copy(alpha = .88f), fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("$photos/20 photos", Icons.Filled.Image)
                Chip("$videos/$MAX_VIDEOS videos", Icons.Filled.Movie)
            }
        }
        // what goes live when
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Rule(Modifier.weight(1f), Icons.Filled.Bolt, "Camera here", "goes live at once", Color(0xFFDCFCE7), Color(0xFF166534))
            Rule(Modifier.weight(1f), Icons.Filled.Verified, "From the gallery", "quick team check", Color(0xFFFEF3C7), Color(0xFF92400E))
        }
        // four actions
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Action(Modifier.weight(1f), Icons.Filled.PhotoCamera, "Take photo", "Live at once", true, onCamera, busy)
            Action(Modifier.weight(1f), Icons.Filled.Videocam, "Record video", "Up to ${Drafts.MAX_VIDEO_SECONDS / 60} min", true, onRecord, busy)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Action(Modifier.weight(1f), Icons.Filled.PhotoLibrary, "Upload photos", "From gallery", false, onPhotos, busy)
            Action(Modifier.weight(1f), Icons.Filled.VideoLibrary, "Upload videos", "From gallery", false, onVideos, busy)
        }
        if (busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Teal); Text("Adding…", color = Brand.Muted, fontSize = 13.sp)
        }
        // the media
        if (media.isEmpty()) Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(16.dp)).border(BorderStroke(1.5.dp, Brand.Line), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.AddPhotoAlternate, null, tint = Brand.Muted)
                Text("Your photos and videos appear here.", color = Brand.Muted, fontSize = 13.sp)
                Text("Start with the front of the property.", color = Brand.Muted, fontSize = 12.sp)
            }
        } else {
            Text("Tap a photo or video to make it the cover.", color = Brand.Muted, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                media.forEachIndexed { i, p -> Tile(p, i == 0, onRemove, onCover) }
            }
        }
    }
}

@Composable
private fun Chip(text: String, icon: ImageVector) {
    Row(Modifier.clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = .16f)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, null, Modifier.size(14.dp), tint = Color.White); Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Rule(modifier: Modifier, icon: ImageVector, title: String, sub: String, bg: Color, fg: Color) {
    Row(modifier.clip(RoundedCornerShape(12.dp)).background(bg).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(16.dp), tint = fg)
        Column { Text(title, color = fg, fontWeight = FontWeight.Bold, fontSize = 12.sp); Text(sub, color = fg, fontSize = 11.sp) }
    }
}

@Composable
private fun Action(modifier: Modifier, icon: ImageVector, title: String, sub: String, primary: Boolean, onClick: () -> Unit, busy: Boolean) {
    Surface(modifier.height(96.dp).clickable(enabled = !busy) { onClick() }, shape = RoundedCornerShape(16.dp),
        color = if (primary) Teal else Color.White, border = if (primary) null else BorderStroke(1.5.dp, Color(0xFF99D5CC))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(if (primary) Color.White.copy(alpha = .18f) else Color(0xFFE6F4F1)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(19.dp), tint = if (primary) Color.White else Teal)
            }
            Column {
                Text(title, color = if (primary) Color.White else Brand.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                Text(sub, color = if (primary) Color.White.copy(alpha = .85f) else Brand.Muted, fontSize = 11.5.sp)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(path: String, cover: Boolean, onRemove: (String) -> Unit, onCover: (String) -> Unit) {
    val ctx = LocalContext.current
    val video = Drafts.isVideo(path)
    val camera = Drafts.sourceOf(path) == "camera"
    val frame by produceState<android.graphics.Bitmap?>(null, path) { if (video) value = withContext(Dispatchers.IO) { videoFrame(ctx, path) } }
    val secs by produceState(0L, path) { if (video) value = withContext(Dispatchers.IO) { videoSeconds(ctx, path) } }
    Box(Modifier.size(104.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0F172A)).combinedClickable(onClick = { if (!cover) onCover(path) })) {
        if (!video) AsyncImage(File(path), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else {
            frame?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            Box(Modifier.align(Alignment.Center).size(34.dp).clip(CircleShape).background(Color.Black.copy(alpha = .55f)), contentAlignment = Alignment.Center) { Icon(Icons.Filled.PlayArrow, "Video", tint = Color.White) }
            if (secs > 0) Text(String.format(java.util.Locale.US, "%d:%02d", secs / 60, secs % 60), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = .6f)).padding(horizontal = 5.dp, vertical = 1.dp))
        }
        if (cover) Text("Cover", color = TealDeep, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.align(Alignment.TopStart).padding(5.dp).clip(RoundedCornerShape(6.dp)).background(Gold).padding(horizontal = 6.dp, vertical = 1.dp))
        Row(Modifier.align(Alignment.BottomStart).padding(5.dp).clip(RoundedCornerShape(6.dp)).background(if (camera) Color(0xFF16A34A) else Color.Black.copy(alpha = .6f)).padding(horizontal = 5.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (camera) Icon(Icons.Filled.Bolt, null, Modifier.size(11.dp), tint = Color.White)
            Text(if (camera) "Camera" else "Gallery", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Surface(Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clickable { onRemove(path) }, shape = CircleShape, color = Color(0xAA000000)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Close, "Remove", Modifier.size(14.dp), tint = Color.White) }
        }
    }
}

private fun videoFrame(ctx: Context, path: String): android.graphics.Bitmap? {
    val r = android.media.MediaMetadataRetriever()
    return try { r.setDataSource(path); r.getFrameAtTime(1_000_000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC) } catch (e: Exception) { null } finally { try { r.release() } catch (e: Exception) { } }
}
private fun videoSeconds(ctx: Context, path: String): Long {
    val r = android.media.MediaMetadataRetriever()
    return try { r.setDataSource(path); (r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000 } catch (e: Exception) { 0L } finally { try { r.release() } catch (e: Exception) { } }
}
