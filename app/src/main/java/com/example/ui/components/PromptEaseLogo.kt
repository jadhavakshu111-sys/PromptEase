package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ElectricBlue

@Composable
fun PromptEaseBadge(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.26f))
            .background(ElectricBlue),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size * 0.64f)) {
            val w = this.size.width
            val h = this.size.height

            // White play triangle on the left
            val playPath = Path().apply {
                moveTo(w * 0.08f, h * 0.16f)
                lineTo(w * 0.48f, h * 0.50f)
                lineTo(w * 0.08f, h * 0.84f)
                close()
            }
            drawPath(path = playPath, color = Color.White)

            // Three rounded horizontal script lines on the right
            val lineStart = w * 0.56f
            val lineRadius = CornerRadius(h * 0.08f, h * 0.08f)
            val lineH = h * 0.13f

            drawRoundRect(
                color = Color.White,
                topLeft = Offset(lineStart, h * 0.20f),
                size = Size(w * 0.36f, lineH),
                cornerRadius = lineRadius,
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(lineStart, h * 0.435f),
                size = Size(w * 0.26f, lineH),
                cornerRadius = lineRadius,
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(lineStart, h * 0.67f),
                size = Size(w * 0.36f, lineH),
                cornerRadius = lineRadius,
            )
        }
    }
}

@Composable
fun PromptEaseHeaderBrand(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PromptEaseBadge(size = 36.dp)
        Text(
            text = "PromptEase",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}
