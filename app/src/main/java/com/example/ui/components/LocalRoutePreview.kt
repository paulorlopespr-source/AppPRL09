package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GpsPoint
import kotlin.math.PI
import kotlin.math.cos

// Local edition: no requests to the Google Maps SDK. The old renderer can be re-enabled in a future edition.
internal const val UseNetworkWorkoutMaps = false

@Composable
internal fun LocalRoutePreview(
    route: List<GpsPoint>,
    current: GpsPoint?,
    routeColor: Color,
    modifier: Modifier = Modifier
) {
    val points = remember(route, current) {
        val samples = if (current != null) route + current else route
        samples.filter { it.latitude.isFinite() && it.longitude.isFinite() &&
            it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 }
    }
    Box(modifier.background(Color(0xFF171523)).semantics {
        contentDescription = if (points.isEmpty()) "Nenhum ponto de GPS registrado" else "Traçado GPS local, sem mapa de ruas"
    }) {
        Canvas(Modifier.fillMaxSize()) {
            val horizontal = Color.White.copy(alpha = 0.07f)
            for (i in 1..5) {
                val x = size.width * i / 6f
                val y = size.height * i / 6f
                drawLine(horizontal, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                drawLine(horizontal, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            if (points.isNotEmpty()) {
                val origin = points.first()
                val xRatio = cos(origin.latitude * PI / 180.0).coerceAtLeast(1e-6)
                val xs = points.map { (((it.longitude - origin.longitude + 540.0) % 360.0) - 180.0) * xRatio }
                val ys = points.map { it.latitude - origin.latitude }
                val minX = xs.minOrNull() ?: 0.0
                val maxX = xs.maxOrNull() ?: 0.0
                val minY = ys.minOrNull() ?: 0.0
                val maxY = ys.maxOrNull() ?: 0.0
                val scale = minOf(size.width * 0.72 / (maxX - minX).coerceAtLeast(1e-6),
                    size.height * 0.60 / (maxY - minY).coerceAtLeast(1e-6))
                val screen = xs.indices.map { i ->
                    Offset((size.width / 2 + (xs[i] - (minX + maxX) / 2) * scale).toFloat(),
                        (size.height / 2 - (ys[i] - (minY + maxY) / 2) * scale).toFloat())
                }
                if (screen.size > 1) {
                    val path = Path().apply {
                        moveTo(screen.first().x, screen.first().y)
                        for (point in screen.drop(1)) lineTo(point.x, point.y)
                    }
                    drawPath(path, routeColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                drawCircle(Color(0xFF41D5A1), radius = 5.dp.toPx(), center = screen.first())
                if (screen.size > 1) drawCircle(Color.White, radius = 4.dp.toPx(), center = screen.last())
            }
        }
        Text(if (points.isEmpty()) "Aguardando GPS" else "Traçado local · sem mapa de ruas",
            color = Color.White, fontSize = 11.sp,
            modifier = if (points.isEmpty()) Modifier.align(Alignment.Center) else Modifier.align(Alignment.BottomStart).padding(8.dp))
    }
}
