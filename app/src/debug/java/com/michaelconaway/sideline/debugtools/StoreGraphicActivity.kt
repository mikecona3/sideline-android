package com.michaelconaway.sideline.debugtools

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.michaelconaway.sideline.R

/**
 * Debug builds only: draws the Play Store feature graphic (1024 x 500 pixels, centered on a black screen) so it can be captured
 * with `adb exec-out screencap` and cropped. Start it with
 * `adb shell am start -n com.michaelconaway.sideline.debug/com.michaelconaway.sideline.debugtools.StoreGraphicActivity`.
 */
class StoreGraphicActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        setContent {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                FeatureGraphic()
            }
        }
    }
}

private val TurfDeep = Color(0xFF0B3A1F)
private val TurfA = Color(0xFF175C30)
private val TurfB = Color(0xFF1B6836)

/** The 1024 x 500 banner: the app icon and name over a football field seen from above, like the app's live field. */
@Composable
private fun FeatureGraphic() {
    val density = LocalDensity.current
    // Exact pixels, whatever the screen density.
    fun px(value: Int) = with(density) { value.toDp() }
    fun pxSp(value: Int) = with(density) { value.toSp() }

    Box(Modifier.requiredSize(px(1024), px(500))) {
        // The field: mowing stripes, yard lines, and a darker wash on the left where the name sits.
        Canvas(Modifier.fillMaxSize()) {
            val stripe = size.width / 16f
            for (i in 0 until 16) drawRect(if (i % 2 == 0) TurfA else TurfB, Offset(i * stripe, 0f), Size(stripe + 1f, size.height))
            for (i in 1 until 16) {
                val x = i * stripe
                drawLine(Color.White.copy(alpha = if (i % 2 == 0) 0.30f else 0.12f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 3f)
            }
            // Hash marks along the top and bottom.
            for (i in 0 until 80) {
                val x = i * size.width / 80f
                drawLine(Color.White.copy(alpha = 0.22f), Offset(x, 24f), Offset(x, 40f), strokeWidth = 3f)
                drawLine(Color.White.copy(alpha = 0.22f), Offset(x, size.height - 40f), Offset(x, size.height - 24f), strokeWidth = 3f)
            }
            drawRect(Brush.horizontalGradient(0f to TurfDeep.copy(alpha = 0.92f), 0.62f to TurfDeep.copy(alpha = 0.55f), 1f to Color.Transparent))
            drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.18f), 0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.28f)))
        }

        Row(
            Modifier.fillMaxHeight().padding(start = px(72)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painterResource(R.drawable.app_icon_image),
                contentDescription = null,
                modifier = Modifier
                    .size(px(256))
                    .shadow(px(24), RoundedCornerShape(px(58)))
                    .clip(RoundedCornerShape(px(58))),
            )
            Spacer(Modifier.width(px(56)))
            Column(verticalArrangement = Arrangement.spacedBy(px(10))) {
                Text("Sideline", color = Color.White, fontSize = pxSp(118), fontWeight = FontWeight.Black, maxLines = 1)
                Text(
                    "Every play, live.",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = pxSp(44),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    "Football · Basketball · Hockey",
                    color = Color(0xFFFFD27A),
                    fontSize = pxSp(30),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}
