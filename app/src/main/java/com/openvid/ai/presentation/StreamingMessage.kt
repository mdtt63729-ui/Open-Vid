package com.openvid.ai.presentation

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.openvid.ui.RichText

/** Markdown text that grows live, with a soft pulsing tail while tokens are still arriving. Height of the tail is reserved to avoid jumps. */
@Composable
fun StreamingMessage(text: String, streaming: Boolean, modifier: Modifier = Modifier) {
    Column(modifier) {
        RichText(text)
        if (streaming) {
            val a by rememberInfiniteTransition(label = "tail").animateFloat(0.2f, 1f, infiniteRepeatable(tween(560, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a")
            Box(Modifier.padding(top = 10.dp).size(8.dp).graphicsLayer { alpha = a; scaleX = 0.6f + 0.4f * a; scaleY = 0.6f + 0.4f * a }
                .background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
}
