package com.peyton.toddlergame

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.*

internal enum class Ornament { CASTLE, STAR, CORAL }
internal class ReefPiece(val type: Ornament, var at: Offset, val born: Float)

/** Store fractions of the tank so a reef survives rotation and folding. One editor gesture owns a piece. */
internal class Reef(saved: String = "", private val save: (String) -> Unit = {}) {
  val pieces = mutableListOf<ReefPiece>()
  var editing = false
    private set
  var selected = Ornament.CASTLE
    private set
  private var owner: Long? = null
  private var moving: ReefPiece? = null
  private var remove = false
  private var start = Offset.Zero

  init {
    for (row in saved.take(1024).split(';').takeLast(12)) {
      val fields = row.split(',')
      if (fields.size != 3) continue
      val kind = Ornament.entries.find { it.name == fields[0] } ?: continue
      val x = fields[1].toFloatOrNull() ?: continue
      val y = fields[2].toFloatOrNull() ?: continue
      if (x in .08f.. .92f && y in .31f.. .91f) pieces += ReefPiece(kind,Offset(x,y),-1f)
    }
  }

  fun tool(i: Int) = Offset(.23f + i * .22f,.16f)
  fun down(id: Long, p: Offset, tank: Offset, t: Float): Boolean {
    if (owner != null || !p.x.isFinite() || !p.y.isFinite()) return true
    val unit = min(tank.x,tank.y)
    fun near(q: Offset) = (p - Offset(q.x*tank.x,q.y*tank.y)).getDistance() <= unit*.11f
    if (near(tool(3))) { editing = !editing; return true }
    if (!editing) return false
    for (kind in Ornament.entries) if (near(tool(kind.ordinal))) {
      selected = kind
      return true
    }
    owner = id
    start = p
    moving = pieces.lastOrNull { near(it.at) }
    remove = moving != null
    if (moving == null) {
      if (pieces.size == 12) pieces.removeAt(0)
      moving = ReefPiece(selected, location(p,tank), t).also { pieces.add(it) }
    }
    return true
  }

  private fun location(p: Offset, tank: Offset) =
    Offset((p.x/tank.x).coerceIn(.08f,.92f),(p.y/tank.y).coerceIn(.31f,.91f))

  fun move(id: Long, p: Offset, tank: Offset) {
    if (id != owner || !p.x.isFinite() || !p.y.isFinite()) return
    if ((p-start).getDistance() > min(tank.x,tank.y)*.035f) remove=false
    if (!remove) moving?.at = location(p,tank)
  }

  fun up(id: Long) {
    if (id != owner) return
    if (remove) pieces.remove(moving)
    moving = null
    owner = null
    save(pieces.joinToString(";") { "${it.type.name},${it.at.x},${it.at.y}" })
  }
}

private fun DrawScope.ornament(kind: Ornament,c: Offset,r: Float,t: Float) {
  fun pt(x:Float,y:Float) = c + Offset(x,y)*r
  fun bar(a:Offset,b:Offset,w:Float,col:Color) = drawLine(col,a,b,r*w,StrokeCap.Round)
  when (kind) {
    Ornament.CASTLE -> {
      for (i in -1..1) {
        val x = i*.57f
        val y = if(i==0) -.79f else -.4f
        clayRect(Rect(pt(x-.31f,y),pt(x+.31f,.7f)),r*.09f,Color(0xFFFFC572))
        clayRect(Rect(pt(x-.36f,y-.18f),pt(x+.36f,y+.1f)),r*.07f,Pal.coral)
        bar(pt(x,y+.34f),pt(x,y+.48f),.18f,Pal.ink)
      }
      bar(pt(0f,.27f),pt(0f,.52f),.39f,Pal.ink)
    }
    Ornament.STAR -> {
      drawStar(c,r,Color(0xFFFFAB46),sin(t)*7f)
      clayCircle(c,r*.46f,Pal.sun,false)
      for(i in listOf(-1,1)) drawCircle(Pal.ink,r*.09f,pt(.19f*i,-.08f))
      drawHeart(pt(0f,.18f),r*.12f,Pal.coral)
    }
    Ornament.CORAL -> {
      for (i in -1..1) {
        val x = i*.53f
        val end = pt(x+.08f*sin(t+i),if(i==0) -.82f else -.43f)
        bar(pt(0f,.75f),pt(x,.18f),.27f,Pal.coral)
        bar(pt(x,.18f),end,.27f,Pal.coral)
        clayCircle(end,r*.2f,Pal.pink,false)
      }
      clayCircle(pt(0f,.63f),r*.34f,Pal.grape,false)
    }
  }
}

internal fun DrawScope.drawReef(reef: Reef, t: Float, tools: Boolean) {
  fun pixel(p:Offset) = Offset(p.x*size.width,p.y*size.height)
  val r = size.minDimension*.082f
  if (!tools) {
    for (piece in reef.pieces) {
      val k = ((t-piece.born)*2f).coerceIn(0f,1f)
      ornament(piece.type,pixel(piece.at),r*(1f+.19f*sin(k*PI.toFloat())),t)
    }
    return
  }
  val button = pixel(reef.tool(3))
  clayCircle(button,r,Color(0xFFFFF0C8))
  if (!reef.editing) {
    ornament(Ornament.CASTLE,button,r*.75f,t)
    return
  }
  val mid = button+Offset(-.14f,.28f)*r
  for (p in listOf(Offset(-.46f,-.05f),Offset(.48f,-.36f)))
    drawLine(Color(0xFF13826B),mid,button+p*r,r*.19f,StrokeCap.Round)
  for(kind in Ornament.entries) {
    val c = pixel(reef.tool(kind.ordinal))
    clayCircle(c,r,if(reef.selected==kind) Pal.sun else Color.White)
    ornament(kind,c,r*.76f,t)
  }
}
