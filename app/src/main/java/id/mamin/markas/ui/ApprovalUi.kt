package com.markas.app.ui

import android.Manifest
import android.net.Uri
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.PermissionRequest
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import kotlinx.coroutines.launch
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.markas.app.R
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.markas.app.data.AppInfo
import com.markas.app.data.ApprovalInbox
import com.markas.app.data.ProxyManager
import com.markas.app.data.Slot
import com.markas.app.data.WebProfiles

/**
 * Full-screen muse.ai inside one slot.
 *
 * The WebView gets the slot's isolated profile before any page loads. With
 * keep-alive on, the WebView instance is cached by the caller and reused, so
 * returning to the slot does not reload the page. Nothing here automates
 * sending, clicking, or approving anything inside the page.
 */
/**
 * Per-slot WebView generation. Evicting/destroying a slot's WebView bumps
 * its generation; the slot window keys its AndroidView by it, so coming
 * back via Recents recreates a fresh WebView instead of showing blank.
 */

@Composable
fun ApprovalDialog(strings: Strings) {
    val item = ApprovalInbox.pending.firstOrNull() ?: return
    var awaitingRuntime by remember(item.id) { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (awaitingRuntime) {
            awaitingRuntime = false
            val granted = results.values.all { it }
            finishApproval(context, item, granted)
        }
    }
    AnimatedDialog(onDismiss = { finishApproval(context, item, false) }) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = strings.approvalTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = String.format(
                    strings.approvalBody,
                    item.origin.ifBlank { item.slotName },
                    item.resources.joinToString(", ") { friendlyResource(it) }
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 12.dp)
            )
            Row {
                TextButton(onClick = { finishApproval(context, item, false) }) {
                    Text(strings.deny)
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = {
                    val runtime = runtimePermissionsFor(item)
                    if (runtime.isEmpty()) {
                        finishApproval(context, item, true)
                    } else {
                        awaitingRuntime = true
                        launcher.launch(runtime.toTypedArray())
                    }
                }) {
                    Text(strings.approve, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun finishApproval(
    context: android.content.Context,
    item: ApprovalInbox.Pending,
    approved: Boolean
) {
    com.markas.app.data.ApprovalNotifier.cancel(context, item.id)
    when (item) {
        is ApprovalInbox.Pending.Web ->
            if (approved) item.request.grant(item.request.resources)
            else item.request.deny()
        is ApprovalInbox.Pending.Geo ->
            item.callback.invoke(item.origin, approved, false)
    }
    ApprovalInbox.resolve(item, approved)
}

private fun runtimePermissionsFor(item: ApprovalInbox.Pending): List<String> {
    val perms = mutableListOf<String>()
    item.resources.forEach { resource ->
        when (resource) {
            PermissionRequest.RESOURCE_VIDEO_CAPTURE -> perms.add(Manifest.permission.CAMERA)
            PermissionRequest.RESOURCE_AUDIO_CAPTURE -> perms.add(Manifest.permission.RECORD_AUDIO)
            "geolocation" -> {
                // Android 12+ ignores a lone FINE request.
                perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
                perms.add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
    }
    return perms.distinct()
}

private fun friendlyResource(resource: String): String = when (resource) {
    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> "kamera / camera"
    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> "mikrofon / microphone"
    PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> "media terproteksi / protected media"
    PermissionRequest.RESOURCE_MIDI_SYSEX -> "MIDI"
    "geolocation" -> "lokasi / location"
    else -> resource
}


