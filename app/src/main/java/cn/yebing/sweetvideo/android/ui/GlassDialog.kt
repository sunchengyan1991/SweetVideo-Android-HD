@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package cn.yebing.sweetvideo.android.ui

import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import cn.yebing.sweetvideo.android.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
        ConfigureGlassWindow(dimAmount = 0.28f, blurRadius = 72)
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
                .combinedClickable(onClick = onDismissRequest)
                .padding(18.dp)
        ) {
            val cardShape = RoundedCornerShape(if (compact) 24.dp else 28.dp)
            val lightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
            val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(
                    alpha = if (supportsBlur) {
                        if (lightSurface) 0.965f else 0.945f
                    } else {
                        if (lightSurface) 0.97f else 0.95f
                    }
                ),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = cardShape,
                shadowElevation = if (compact) 22.dp else 20.dp,
                tonalElevation = 0.dp,
                modifier = modifier.fillMaxWidth(if (compact) 0.74f else 0.92f)
                    .widthIn(max = if (compact) 360.dp else 640.dp)
                    .heightIn(max = maxHeight * 0.86f)
                    .border(
                        width = 1.dp,
                        color = if (lightSurface) {
                            Color.White.copy(alpha = 0.68f)
                        } else {
                            Color.White.copy(alpha = 0.16f)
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
fun PreviewMenuDialog(
    onDismissRequest: () -> Unit,
    preview: @Composable () -> Unit,
    content: @Composable ColumnScope.((() -> Unit) -> Unit) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    var dismissing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dismissThen: (() -> Unit) -> Unit = { after ->
        if (!dismissing) {
            dismissing = true
            visible = false
            scope.launch {
                delay(260)
                onDismissRequest()
                after()
            }
        }
    }
    LaunchedEffect(Unit) {
        visible = true
    }
    Dialog(
        onDismissRequest = { dismissThen {} },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ConfigureGlassWindow(dimAmount = 0.24f, blurRadius = 76, windowAnimation = false)
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
                .combinedClickable(onClick = { dismissThen {} })
                .padding(18.dp)
        ) {
            val landscape = maxWidth > maxHeight
            val availableHeight = maxHeight
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(190, easing = LinearOutSlowInEasing)) +
                    scaleIn(
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = 340f),
                        initialScale = 0.965f
                    ) +
                    slideInVertically(
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f)
                    ) { it / 24 },
                exit = fadeOut(tween(190, easing = FastOutLinearInEasing)) +
                    scaleOut(
                        tween(220, easing = FastOutSlowInEasing),
                        targetScale = 0.965f
                    ) +
                    slideOutVertically(
                        tween(220, easing = FastOutSlowInEasing)
                    ) { it / 28 }
            ) {
                if (landscape) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.fillMaxWidth(0.88f).widthIn(max = 820.dp)
                    ) {
                        GlassSurface(Modifier.weight(1f)) { preview() }
                        Spacer(Modifier.width(12.dp))
                        GlassSurface(
                            Modifier.widthIn(min = 260.dp, max = 320.dp)
                                .heightIn(max = availableHeight * 0.9f)
                        ) {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState())
                            ) {
                                content(dismissThen)
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(0.92f)
                            .widthIn(max = 440.dp)
                            .heightIn(max = maxHeight * 0.94f)
                    ) {
                        GlassSurface(Modifier.fillMaxWidth()) { preview() }
                        Spacer(Modifier.height(10.dp))
                        GlassSurface(
                            Modifier.fillMaxWidth(0.66f)
                                .heightIn(max = availableHeight * 0.58f)
                        ) {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState())
                            ) {
                                content(dismissThen)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassSurface(
    modifier: Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    val lightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(
            alpha = if (supportsBlur) {
                if (lightSurface) 0.965f else 0.945f
            } else {
                if (lightSurface) 0.97f else 0.95f
            }
        ),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = shape,
        shadowElevation = 22.dp,
        tonalElevation = 0.dp,
        modifier = modifier.border(
            width = 1.dp,
            color = if (lightSurface) {
                Color.White.copy(alpha = 0.68f)
            } else {
                Color.White.copy(alpha = 0.16f)
            },
            shape = shape
        ).combinedClickable(onClick = {})
    ) {
        content()
    }
}

@Composable
private fun ConfigureGlassWindow(
    dimAmount: Float = 0.44f,
    blurRadius: Int = 48,
    windowAnimation: Boolean = true
) {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        window.setDimAmount(dimAmount)
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.attributes = window.attributes.apply {
            windowAnimations = if (windowAnimation) R.style.SweetVideoDialogAnimation else 0
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply {
                blurBehindRadius = blurRadius
                windowAnimations = if (windowAnimation) R.style.SweetVideoDialogAnimation else 0
            }
        }
    }
}

private fun Color.luminance(): Float =
    red * 0.299f + green * 0.587f + blue * 0.114f
