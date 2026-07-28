@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package cn.yebing.sweetvideo.android.ui

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

@Composable
fun GlassDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ConfigureGlassWindow()
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
                .combinedClickable(onClick = onDismissRequest)
                .padding(18.dp)
        ) {
            val cardShape = RoundedCornerShape(if (compact) 24.dp else 28.dp)
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(
                    alpha = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
                        0.985f
                    } else {
                        0.97f
                    }
                ),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = cardShape,
                shadowElevation = if (compact) 30.dp else 26.dp,
                tonalElevation = 2.dp,
                modifier = modifier.fillMaxWidth(if (compact) 0.74f else 0.92f)
                    .widthIn(max = if (compact) 360.dp else 640.dp)
                    .heightIn(max = maxHeight * 0.86f)
                    .border(
                        width = 1.dp,
                        color = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
                            Color.White.copy(alpha = 0.94f)
                        } else {
                            Color.White.copy(alpha = 0.22f)
                        },
                        shape = cardShape
                    )
                    .combinedClickable(onClick = {})
            ) {
                Column(content = content)
            }
        }
    }
}

@Composable
private fun ConfigureGlassWindow() {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        window.setDimAmount(0.44f)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply {
                blurBehindRadius = 48
            }
        }
    }
}

private fun Color.luminance(): Float =
    red * 0.299f + green * 0.587f + blue * 0.114f
