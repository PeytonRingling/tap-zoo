package com.peyton.toddlergame

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.*

/** Paintings she kept (v14.9, PaintingsTest): pictures of her own strokes, in the app's private files like the family photos. The newest
 *  one stands on the easel in the art corner; when there are [LIMIT], a new one takes the place of the oldest. */
internal object Paintings : PhotoShelf("paintings", 12) {
  const val LIMIT = 12
  /** Each child has their own ([Kids]). */
  internal fun folder(child: Int) = if (child == 1) "paintings2" else "paintings"
  override val folder get() = folder(Kids.now)
  /** Longest side of a saved picture. */
  const val SIDE = 900
  val newest get() = images.lastOrNull()?.second

  /** Every stroke of [ink] again, bright and whole, however much of it has already faded from the screen. */
  internal fun picture(ink: List<Trail>, w: Float, h: Float): ImageBitmap {
    val k = SIDE / max(w, h); val img = ImageBitmap(max(1, (w * k).toInt()), max(1, (h * k).toInt()))
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(img.width.toFloat(), img.height.toFloat())) {
      modeBackdrop(Color(0xFF0B0B2E), Color(0xFF3A0F4F), 0f, night = true, calm = true)
      for (i in 0 until 40) drawCircle(Color.White.copy(alpha = 0.3f), 1.2f + i % 3, Offset(size.width * ((i * 0.381966f) % 1f), size.height * ((i * 0.27f + 0.1f) % 1f)))
      for (tr in ink) drawTrail(tr, min(size.width, size.height) * 0.035f, k) { 1f }
    }
    return img
  }
  /** Shows it at once and writes it in the background. */
  fun keep(c: Context, img: ImageBitmap) {
    val gone = if (images.size + broken.size >= LIMIT) images.firstOrNull()?.first ?: broken.first() else null
    if (gone != null && !remove(gone)) { images.removeAll { it.first == gone }; broken.remove(gone) }
    val f = File(File(root(c), "photos").apply { mkdirs() }, java.util.UUID.randomUUID().toString() + ".jpg")
    images += f to img
    Thread {
      try { val tmp = File(c.cacheDir, f.name); tmp.outputStream().use { img.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, 90, it) }; if (!tmp.renameTo(f)) tmp.delete() } catch (_: Exception) {}
    }.start()
  }
}

/** One stroke, [k] times its size; [alpha] is how much of it is left at a point drawn at that time. */
internal fun DrawScope.drawTrail(tr: Trail, base: Float, k: Float = 1f, t: Float = 0f, alpha: (Float) -> Float) {
  val pts = tr.pts
  for (i in 1 until pts.size) {
    val a = pts[i - 1]; val b = pts[i]; val al = alpha(b.t)
    val col = when (tr.style) { 1 -> Color.hsv(40f + (i % 6) * 3f, 0.78f, 1f); 2 -> Color.hsv(b.hue, 0.28f, 1f); else -> Color.hsv(b.hue, 0.85f, 1f) }
    val s = Offset(a.x, a.y) * k; val e = Offset(b.x, b.y) * k
    drawLine(col.copy(alpha = 0.12f * al), s, e, base * 2.6f, StrokeCap.Round)
    drawLine(col.copy(alpha = 0.4f * al), s, e, base * 1.3f, StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.9f * al), s, e, base * 0.4f, StrokeCap.Round)
    if (tr.style > 0 && i % 5 == 0) drawStar(e, base * (0.5f + 0.5f * abs(sin(t * 9f + i))), Color.White.copy(alpha = 0.9f * al), t * 40f, points = 4)
  }
  if (pts.size == 1) drawCircle(Color.hsv(pts[0].hue, 0.85f, 1f).copy(alpha = 0.5f), base * 1.3f, Offset(pts[0].x, pts[0].y) * k)
}

/** The whole picture, never cropped, in a wooden frame [w] wide around [c]. */
internal fun DrawScope.drawPainting(img: ImageBitmap, c: Offset, w: Float, h: Float, tilt: Float = 0f, alpha: Float = 1f) = rotate(tilt, c) {
  val k = min(w / img.width, h / img.height); val iw = img.width * k; val ih = img.height * k; val b = min(iw, ih) * 0.07f
  val r = Rect(c.x - iw / 2, c.y - ih / 2, c.x + iw / 2, c.y + ih / 2)
  drawRoundRect(Pal.shadow.copy(alpha = 0.2f * alpha), r.topLeft - Offset(b, b * 0.4f), Size(iw + b * 2, ih + b * 2.2f), androidx.compose.ui.geometry.CornerRadius(b))
  drawRoundRect(Color(0xFFD9A05B).copy(alpha = alpha), r.topLeft - Offset(b, b), Size(iw + b * 2, ih + b * 2), androidx.compose.ui.geometry.CornerRadius(b))
  drawRect(Color.White.copy(alpha = alpha), r.topLeft - Offset(b * 0.25f, b * 0.25f), Size(iw + b * 0.5f, ih + b * 0.5f))
  drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(r.left.toInt(), r.top.toInt()), IntSize(max(1, iw.toInt()), max(1, ih.toInt())), alpha = alpha)
}

/** "Keep it": a picture frame with a heart, beside the mixing button. [ready] = there is something to keep. */
internal fun DrawScope.drawKeepButton(rc: Rect, ready: Boolean, t: Float) {
  val c = rc.center; val r = rc.width / 2 * (if (ready) 1f + 0.03f * sin(t * 3f) else 0.94f); val a = if (ready) 1f else 0.45f
  if (ready) clayCircle(c, r, Color.White.copy(alpha = 0.92f)) else drawCircle(Color.White.copy(alpha = 0.3f), r, c)
  val f = Rect(c.x - r * 0.52f, c.y - r * 0.44f, c.x + r * 0.52f, c.y + r * 0.44f)
  drawRoundRect(Color(0xFFD9A05B).copy(alpha = a), f.topLeft, f.size, androidx.compose.ui.geometry.CornerRadius(r * 0.1f))
  val i = f.deflate(r * 0.11f); drawRect(Color(0xFF3B2A7A).copy(alpha = a), i.topLeft, i.size)
  drawHeart(c + Offset(0f, r * 0.02f), r * 0.24f, Pal.pink.copy(alpha = a))
}

/** Parent settings: her paintings, and a way to take one down. */
@Composable
internal fun PaintingSettings(label: TextStyle) {
  if (Paintings.images.isEmpty()) return
  var confirm by remember { mutableStateOf<File?>(null) }
  Column(Modifier.testTag("paintings"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    BasicText("Paintings", style = label)
    BasicText("The frame button in Paint keeps a picture. It hangs in the art corner on the map; the 12 newest stay.", style = TextStyle(fontSize = 13.sp, color = Color(0xFF666677)))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      for ((f, img) in Paintings.images.asReversed()) Box(Modifier.size(112.dp, 96.dp)) {
        Canvas(Modifier.fillMaxSize()) { drawPainting(img, center, size.width * 0.84f, size.height * 0.84f) }
        Box(Modifier.align(Alignment.TopEnd).size(26.dp).background(Color(0xFFFF5D5D), RoundedCornerShape(13.dp)).clickable { confirm = f }.testTag("painting_remove"), contentAlignment = Alignment.Center) {
          BasicText("✕", style = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)) }
      }
    }
  }
  confirm?.let { f -> FamilyDialog("Take this painting down for good?", { confirm = null }) { Chip("Take it down") { Paintings.remove(f); confirm = null } } }
}
