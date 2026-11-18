// Written by Mudlej. License is GPLv3.

package com.gitlab.mudlej.MjPdfReader.ui.homescreen

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.gitlab.mudlej.MjPdfReader.R
import com.gitlab.mudlej.MjPdfReader.core.PermissionManager
import com.gitlab.mudlej.MjPdfReader.core.io.UriCanonicalizer
import com.gitlab.mudlej.MjPdfReader.ui.home.CoverCache
import com.gitlab.mudlej.MjPdfReader.ui.reader.MainActivity
import java.io.File
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeScreenPinner(
    private val activity: AppCompatActivity,
    private val permissionManager: PermissionManager,
    private val scope: CoroutineScope,
    private val showMessage: (Int) -> Unit,
) {

    fun pin(uri: Uri, coverKey: String?, title: String) {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(activity)) {
            showMessage(R.string.add_to_home_screen_not_supported)
            return
        }
        if (!permissionManager.hasFullAccess()) {
            permissionManager.requestFullAccess(R.string.add_to_home_screen_needs_access) {
                pin(uri, coverKey, title)
            }
            return
        }
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching { UriCanonicalizer.canonicalize(activity, uri)?.canonicalFile }
                    .getOrNull()
                    ?.takeIf { it.isFile }
            }
            if (file == null) {
                showMessage(R.string.add_to_home_screen_not_a_device_file)
                return@launch
            }
            val icon = withContext(Dispatchers.IO) { shortcutIcon(file, coverKey) }
            val label = title.ifBlank { file.nameWithoutExtension }
            val shortcut = ShortcutInfoCompat.Builder(activity, shortcutId(file))
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(icon)
                .setIntent(
                    Intent(Intent.ACTION_VIEW, Uri.fromFile(file), activity, MainActivity::class.java)
                )
                .build()
            val requested = runCatching {
                ShortcutManagerCompat.requestPinShortcut(activity, shortcut, null)
            }.getOrDefault(false)
            if (!requested) {
                showMessage(R.string.add_to_home_screen_failed)
            }
        }
    }

    private suspend fun shortcutIcon(file: File, coverKey: String?): IconCompat {
        val cover = runCatching {
            CoverCache.getInstance(activity).load(
                coverKey ?: shortcutId(file),
                Uri.fromFile(file),
                COVER_WIDTH_PX,
                persist = false,
            )
        }.getOrNull() ?: return IconCompat.createWithResource(activity, R.mipmap.ic_launcher)
        return IconCompat.createWithAdaptiveBitmap(composeIcon(cover))
    }

    private fun composeIcon(cover: Bitmap): Bitmap {
        val icon = Bitmap.createBitmap(ICON_SIZE_PX, ICON_SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(icon)
        canvas.drawColor(ContextCompat.getColor(activity, R.color.ic_launcher_background))
        val page = pinnedPageRect(ICON_SIZE_PX.toFloat(), cover.width.toFloat(), cover.height.toFloat())
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PAGE_COLOR
            setShadowLayer(ICON_SIZE_PX * SHADOW_RADIUS_RATIO, 0f, ICON_SIZE_PX * SHADOW_OFFSET_RATIO, SHADOW_COLOR)
        }
        val pageRect = RectF(page.left, page.top, page.right, page.bottom)
        canvas.drawRect(pageRect, shadow)
        canvas.drawBitmap(cover, null, pageRect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return icon
    }

    private fun shortcutId(file: File): String = "pdf:${file.path}"

    private companion object {
        const val ICON_SIZE_PX = 432
        const val COVER_WIDTH_PX = 256
        const val PAGE_COLOR = 0xFFFFFFFF.toInt()
        const val SHADOW_COLOR = 0x66000000
        const val SHADOW_RADIUS_RATIO = 0.03f
        const val SHADOW_OFFSET_RATIO = 0.01f
    }
}

private const val ADAPTIVE_ICON_SIZE_DP = 108f
private const val PAGE_DIAGONAL_DP = 62f

internal data class PinnedPage(val left: Float, val top: Float, val right: Float, val bottom: Float)

internal fun pinnedPageRect(iconSize: Float, coverWidth: Float, coverHeight: Float): PinnedPage {
    val diagonal = iconSize * PAGE_DIAGONAL_DP / ADAPTIVE_ICON_SIZE_DP
    val scale = diagonal / sqrt(coverWidth * coverWidth + coverHeight * coverHeight)
    val width = coverWidth * scale
    val height = coverHeight * scale
    val left = (iconSize - width) / 2f
    val top = (iconSize - height) / 2f
    return PinnedPage(left, top, left + width, top + height)
}
