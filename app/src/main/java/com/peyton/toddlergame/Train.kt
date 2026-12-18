package com.peyton.toddlergame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.*

/** A travelling stage. Each wagon plays a different pitch and picks up another singer. */
internal class TrainModel(private val sink: SoundSink = GameSound) {
  var w = 1f
  var h = 1f
  var t = 0f
  var distance = 0f
    private set
  private var boost = 0f
  val riders = intArrayOf(Critter.CAT.ordinal, Critter.DUCK.ordinal)
  val played = FloatArray(3) { -10f }
  val r get() = min(w * .153f, h * .24f)
  val track get() = h * .64f + r * .52f
  fun center(i: Int) = Offset(w * .5f + (i - 1) * r * 2.12f, track - r * .8f)

  fun tap(p: Offset) {
    if (!p.x.isFinite() || !p.y.isFinite()) return
    val i = when {
      p.x < w / 2 - r * 1.06f -> 0
      p.x > w / 2 + r * 1.06f -> 2
      else -> 1
    }
    if (t - played[i] < .12f) return
    played[i] = t
    boost = 1f
    if (i == 2) {
      sink.play(Sfx.xylo[2], .45f)
      sink.play(Sfx.xylo[4], .34f)
    } else {
      riders[i] = (riders[i] + 1) % Critter.entries.size
      sink.animal(Critter.entries[riders[i]], .54f)
      sink.play(Sfx.xylo[i], .19f)
    }
    sink.haptic()
  }

  fun step(dt: Float) {
    if (!dt.isFinite()) return
    val d = dt.coerceIn(0f, .1f)
    boost *= exp(-1.6f * d)
    distance += d * (.45f + 2.4f * boost)
  }
}

private fun DrawScope.chassis(c: Offset, r: Float, angle: Float) {
  fun pt(x: Float, y: Float) = c + Offset(x, y) * r
  clayRect(Rect(pt(-.97f,.25f), pt(.97f,.49f)), r*.1f, Pal.ink)
  val crank = Offset(cos(angle), sin(angle)) * (r*.115f)
  for (side in listOf(-.56f,.56f)) {
    val hub = pt(side,.54f)
    clayCircle(hub, r*.26f, Color(0xFF314166), false)
    clayCircle(hub, r*.19f, Pal.sun, false)
    drawCircle(Pal.coral, r*.07f, hub)
  }
  drawLine(Color.White, pt(-.56f,.54f)+crank, pt(.56f,.54f)+crank, r*.07f, StrokeCap.Round)
}

internal fun DrawScope.locomotive(c: Offset, r: Float, angle: Float) {
  fun box(x: Float,y: Float,w: Float,h: Float,col: Color) {
    val a = c + Offset(x,y)*r
    clayRect(Rect(a,a+Offset(w,h)*r), min(w,h)*r*.24f, col)
  }
  box(.35f,-.91f,.33f,.72f,Pal.ink)
  box(.26f,-.96f,.51f,.2f,Pal.sun)
  box(-.42f,-.42f,1.29f,.8f,Pal.coral)
  box(-.86f,-.96f,.88f,1.32f,Color(0xFF287BCD))
  box(-.72f,-.76f,.58f,.53f,Color(0xFFC8F6FF))
  box(-.97f,-1.07f,1.1f,.22f,Pal.coral)
  clayCircle(c+Offset(.85f,-.12f)*r,.18f*r,Pal.sun,false)
  drawStar(c+Offset(.38f,-.03f)*r,.24f*r,Color.White)
  chassis(c,r,angle)
}

@Composable
internal fun TrainScreen() {
  val m = remember { TrainModel() }
  val time = rememberTicker { dt,t -> m.t=t; m.step(dt) }
  Canvas(Modifier.fillMaxSize().onSizeChanged { m.w=it.width.toFloat(); m.h=it.height.toFloat() }
    .multiTouch(Unit, onDown = { _,p -> m.tap(p) })) {
    val t = time.value
    val r = m.r
    val y = m.track
    val d = m.distance
    modeBackdrop(Color(0xFF83D8FF), Color(0xFFFFF3CB), t, calm=true)
    clayCircle(Offset(m.w*.22f,m.h*.22f),r*.63f,Pal.sun,false)
    // Wrap whole patterns so colours and heights stay with each object as it scrolls.
    for (i in -1..4) {
      val x = m.w * (i*.37f - (d*.012f % .74f))
      for (j in -1..1) drawCircle(Color.White,r*(if (j==0) .43f else .29f),Offset(x+j*r*.39f,m.h*(.23f+(i+2)%2*.1f)-if(j==0) r*.15f else 0f))
    }
    for (i in -1..7) {
      val x = (i*2.5f - d*.24f % 5f)*r
      drawCircle(if(i%2==0) Color(0xFF75CDAD) else Color(0xFF9FDD8D), r*2.65f, Offset(x,y+r))
    }
    drawRect(Color(0xFFB9E786),Offset(0f,y))
    for (i in 0..26) {
      val x = (i*.41f - d%1.23f)*r
      drawLine(Color(0xFF996445),Offset(x,y),Offset(x-r*.06f,y+r*.19f),r*.17f,StrokeCap.Round)
      val flower = Offset(x,y+r*.62f+(i%3)*r*.22f)
      drawCircle(Color.White,r*.09f,flower)
      drawCircle(Pal.sun,r*.046f,flower)
    }
    if (m.h > m.w * 1.35f) {
      // The near verge moves faster than the sleepers and hills.
      for (i in 0..10) {
        val base = Offset((i * 1.2f - d * 1.5f % 2.4f) * r, m.h + .06f*r)
        val bloom = base + Offset(.13f*sin(t*1.3f+i%2), -.86f - .6f*(i%2))*r
        drawLine(Color(0xFF55B677), base, bloom, r*.08f, StrokeCap.Round)
        for (j in 0..4) {
          val petal = bloom + Offset(cos(j*1.257f), sin(j*1.257f)) * (r*.19f)
          drawCircle(if (i%2==0) Color.White else Color(0xFFFFA3AD), r*.15f, petal)
        }
        clayCircle(bloom,r*.15f,Pal.sun,false)
      }
    }
    drawLine(Pal.ink,Offset(0f,y),Offset(m.w,y),r*.09f)
    drawLine(Pal.ink,m.center(0)+Offset(0f,r*.4f),m.center(2)+Offset(0f,r*.4f),r*.12f)
    for (i in 0..2) {
      val c = m.center(i)
      val k = ((t-m.played[i])/.85f).coerceIn(0f,1f)
      val hop = sin(PI.toFloat()*k)
      val angle = d/.26f
      if (i==2) {
        locomotive(c,r,angle)
        for (j in 0..4) {
          val u = (t*.52f+j*.2f)%1f
          drawCircle(Color.White.copy(alpha=.85f*(1-u)),r*(.12f+u*.32f+hop*.11f),
            c+Offset(.51f-u*u*1.8f,-1.1f-u*1.55f)*r)
        }
      } else {
        val head = c+Offset(0f,-.68f-hop*.31f+.035f*sin(angle+i))*r
        val blink = if ((t + i * 1.3f) % 3.8f < .12f) 1f else 0f
        val sing = if (k < 1f) abs(sin(k * 13f)) * hop else 0f
        drawCritter(Critter.entries[m.riders[i]],head,r*.63f,Offset.Zero,blink,sing)
        clayRect(Rect(c+Offset(-.92f,-.24f)*r,c+Offset(.92f,.39f)*r),r*.16f,if(i==0) Pal.grape else Pal.mint)
        drawNote(c+Offset(0f,.06f)*r,r*.2f,Color.White)
        chassis(c,r,angle)
      }
      if (k<1f) drawNote(c+Offset(-.4f,-1.25f-1.3f*k)*r,r*.25f,Pal.grape.copy(alpha=1-k))
    }
  }
}
