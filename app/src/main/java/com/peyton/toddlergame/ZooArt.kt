package com.peyton.toddlergame

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*

private val spruce = Color(0xFF174957)
private val cream = Color(0xFFFFFAE4)
private val peach = Color(0xFFFF706C)
private val mint = Color(0xFF41BFA0)
private val gold = Color(0xFFFFCE45)
private val denim = Color(0xFF5080DD)

private fun DrawScope.bean(c: Offset, x: Float, y: Float, color: Color) =
  drawOval(color, c - Offset(x,y), Size(2*x,2*y))

private fun DrawScope.bloom(c: Offset, r: Float, col: Color) {
  for (i in 0..5) drawCircle(col, r*.39f, c + Offset(cos(i*1.0472f), sin(i*1.0472f))*r*.57f)
  drawCircle(gold, .42f*r, c)
}

internal fun DrawScope.zooBadge(c: Offset, r: Float, t: Float) {
  drawCritter(Critter.LION, c, r*.87f, Offset.Zero, 0f, .4f + .25f*sin(t*3))
  bloom(c+Offset(.62f,.53f)*r, .42f*r, Color.White)
}

private fun DrawScope.care(i: Int, c: Offset, r: Float) {
  when (i) {
    0 -> rotate(-27f,c) {
      drawLine(Color(0xFFE8A25C), c-Offset(.55f*r,0f), c+Offset(.55f*r,0f), .75f*r, StrokeCap.Round)
      drawRoundRect(cream,c-Offset(.33f,.32f)*r,Size(.66f*r,.64f*r),CornerRadius(.12f*r))
      drawHeart(c, r*.23f, peach)
    }
    1 -> {
      drawCircle(denim, .43f*r, c+Offset(.53f,-.08f)*r, style=Stroke(.18f*r))
      drawRoundRect(Color(0xFF65C7ED), c-Offset(.76f,.59f)*r, Size(1.32f*r,1.32f*r),CornerRadius(.27f*r))
      bean(c-Offset(.1f,.5f)*r,.66f*r,.18f*r,Color.White)
      bean(c-Offset(.1f,.48f)*r,.51f*r,.12f*r,denim)
      drawHeart(c+Offset(-.1f,.17f)*r,.36f*r,cream)
    }
    else -> rotate(12f,c) {
      for (a in listOf(-1f,1f)) for (b in listOf(-1f,1f))
        drawCircle(Color(0xFFA69AEC),.24f*r,c+Offset(a*.7f,b*.48f)*r)
      drawRoundRect(Color(0xFFBFB5FF),c-Offset(.86f,.64f)*r,Size(1.72f*r,1.28f*r),CornerRadius(.4f*r))
      drawStar(c,.45f*r,cream)
    }
  }
}

private fun DrawScope.relic(i: Int, c: Offset, r: Float, col: Color) {
  when (i) {
    0 -> {
      drawCircle(col,.68f*r,c-Offset(.18f,.12f)*r)
      bean(c+Offset(.35f,.16f)*r,.6f*r,.4f*r,col)
      drawCircle(spruce,.17f*r,c-Offset(.23f,.19f)*r)
      drawCircle(spruce,.08f*r,c+Offset(.63f,.1f)*r)
    }
    1 -> {
      drawLine(col,c-Offset(.78f, .46f)*r,c+Offset(.78f,-.46f)*r,.25f*r,StrokeCap.Round)
      for (j in -1..1) drawArc(col,0f,180f,false,c+Offset(j*.53f-.22f,-.54f)*r,Size(.44f*r,1.14f*r),style=Stroke(.17f*r))
    }
    else -> rotate(-32f,c) {
      drawLine(col,c-Offset(.61f*r,0f),c+Offset(.61f*r,0f),.38f*r,StrokeCap.Round)
      for (a in listOf(-1f,1f)) for (b in listOf(-1f,1f))
        drawCircle(col,.25f*r,c+Offset(a*.64f,b*.16f)*r)
    }
  }
}

private fun DrawScope.dino(c: Offset, r: Float, n: Int, t: Float) {
  fun p(x: Float,y: Float) = c + Offset(x,y)*r
  val live = n == 3
  val skin = if (live) mint else Color(0xFF478498)
  drawLine(skin,p(.39f,0f),p(.68f,-.57f),.4f*r,StrokeCap.Round)
  drawLine(skin,p(-.39f,.06f),p(-1.04f,-.19f+.09f*sin(t*4)),.28f*r,StrokeCap.Round)
  for (i in -1..1) drawCircle(if (live) gold else Color(0xFF355E76),.14f*r,p(i*.26f,-.36f))
  bean(c,.72f*r,.48f*r,skin)
  for (i in listOf(-1,1)) drawLine(skin,p(i*.36f,.19f),p(i*.36f,.58f),.32f*r,StrokeCap.Round)
  bean(p(.76f,-.56f),.47f*r,.36f*r,skin)
  if (live) {
    bean(p(0f,.13f),.45f*r,.27f*r,Color(0xFFA9EBD1))
    drawCircle(spruce,.08f*r,p(.67f,-.65f))
    drawCircle(Color.White,.027f*r,p(.65f,-.68f))
    drawCircle(peach,.063f*r,p(.61f,-.48f))
    drawArc(spruce,5f,160f,false,p(.79f,-.6f),Size(.25f*r,.19f*r),style=Stroke(.036f*r,cap=StrokeCap.Round))
  } else {
    if (n>=1) relic(0,p(.78f,-.5f),r*.46f,cream)
    if (n>=2) relic(1,c,r*.6f,cream)
  }
}

private fun DrawScope.scene(m: ZooModel, t: Float) {
  val w = size.width; val h = size.height; val r = m.r
  val dark = m.place == ZooPlace.TALE && m.page in 3..5
  val dig = m.place == ZooPlace.DIG
  drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF303164),Color(0xFFA887CB))
    else listOf(Color(0xFF88DAFA), Color(0xFFFFF4CC)),endY=h*.62f))
  drawCircle(if (dark) cream else gold, r*.64f,Offset(w*.82f,h*.14f))
  drawCloud(Offset(w*.2f+r*.2f*sin(t*.4f),.19f*h),r*.71f, Color.White.copy(.68f))
  for (i in 0..3) bean(Offset(i*w/3f,.68f*h),.36f*w,(.24f+.047f*(i%2))*h,
    if (dark) Color(0xFF62709C) else if (dig) Color(0xFFEBA674) else Color(0xFF7CCC9F))
  bean(Offset(.5f*w,.89f*h),w,.37f*h,if (dig) Color(0xFFFFD18B) else if (dark) Color(0xFF475378) else Color(0xFFB3E27E))
  for (i in 0..16) {
    val pt = Offset((i*37%100)*w*.01f,(.56f+(i*17%19)*.01f)*h)
    bean(pt,.08f*r,.04f*r,spruce.copy(.14f))
    if (dark) drawStar(Offset(pt.x, (i*13%40)*h*.01f), r*.065f,cream,t)
  }
}

private fun DrawScope.ornament(i: Int, c: Offset, r: Float) {
  when(i) {
    0,1 -> {
      drawLine(spruce,c,c+Offset(0f,.71f*r),r*.09f,StrokeCap.Round)
      bloom(c,r*.63f,if(i==0) Color.White else peach)
    }
    2 -> {
      bean(c+Offset(0f,.27f*r),.32f*r,.51f*r,cream)
      bean(c,.81f*r,.51f*r,peach)
      for (j in -1..1) drawCircle(Color.White,r*.116f,c+Offset(j*.43f,-.22f+.16f*abs(j))*r)
    }
    3 -> {
      drawLine(Color(0xFFAC6E4E),c,c+Offset(0f,r*.8f),.22f*r)
      drawCloud(c,r*.86f,mint)
      drawCircle(peach,r*.16f,c+Offset(.31f,.08f)*r)
    }
    else -> drawStar(c,.79f*r,gold)
  }
}

internal fun DrawScope.drawZoo(m: ZooModel, t: Float, photo: ImageBitmap? = null) {
  if (size.minDimension < 2f) return
  m.w=size.width; m.h=size.height
  val r=m.r; val c=m.middle; val age=t-m.last
  val hop = if (m.finished) abs(sin(age*7f))*.32f else if (age in 0f..0.42f) sin(age*7.48f)*.18f else 0f
  val face=c-Offset(0f,r*(hop+.04f*sin(3*t)))
  val blink=if (t%3.6f<.12f) 1f else 0f
  scene(m,t)
  when (m.place) {
    ZooPlace.GARDEN -> {
      // Each resident keeps its own pair of plants and a different little clearing.
      val water = m.friend == Critter.DUCK || m.friend == Critter.FROG
      val sand = m.friend == Critter.ELEPHANT || m.friend == Critter.LION
      val base = Offset(c.x, .52f*m.h)
      val ground = if (water) Color(0xFF4BBADB) else if (sand) Color(0xFFFFCB75) else Color(0xFF68C996)
      bean(base, r*2.8f, .55f*r, ground)
      bean(base, r*2.5f, .45f*r, Color.White.copy(.19f))
      for (i in -1..1 step 2) {
        val leaf = base+Offset(i*r*1.86f, -.12f*r)
        bean(leaf,.42f*r,.12f*r,if(water) mint else spruce.copy(.16f))
        if (water) bloom(leaf-Offset(0f,.15f*r),.21f*r,Color.White)
        else ornament(if(sand) 3 else 2, leaf-Offset(0f,.63f*r),.84f*r)
      }
      bean(c+Offset(0f,1.34f*r),1.01f*r,.19f*r,spruce.copy(.17f))
      drawCritter(m.friend,face,r*1.22f,Offset.Zero,blink,.24f+hop)
      for (i in 0..2) {
        val pt=m.slot(i)
        if(i==1) {
          drawCircle(cream,r*.8f,pt)
          drawCritter(m.friend,pt,r*.56f,Offset.Zero,0f,.4f,true)
        } else rotate(sin(t*2+i)*6,pt) { ornament(m.decoration(i),pt-Offset(0f,.21f*r),r*(if(m.chosen==i)1+hop else 1f)) }
      }
      for (i in 0..5) drawStar(Offset(c.x+(i-2.5f)*.46f*r,.095f*m.h),r*(if(i==m.resident) .26f else .185f),if(i<m.unlocked) gold else Color.White.copy(.65f))
    }
    ZooPlace.DIG -> {
      val sliding = m.built > 0 && m.chosen == m.built - 1 && age in 0f.. .36f
      dino(face,r*1.55f,if (sliding) m.built - 1 else m.built,t)
      if (sliding) {
        val part = m.built - 1
        val from = m.slot(part)
        val to = face + when (part) {
          0 -> Offset(.78f,-.5f)
          1 -> Offset.Zero
          else -> Offset(-.36f,.39f)
        } * (r*1.55f)
        val u = age / .36f
        val pt = from + (to-from)*(u*u*(3-2*u)) - Offset(0f, sin(u*PI.toFloat())*.55f*r)
        rotate((1-u)*-28f,pt) { relic(part,pt,r*.76f,cream) }
      }
      for(i in 0..2) {
        val pt=m.slot(i)
        val col=Color(0xFF915337)
        bean(pt,r*.99f,r*.74f,col)
        if (i>=m.built) relic(i,pt,.76f*r,cream)
        if (m.dug[i]<2) {
          val h=if(m.dug[i]==0) .75f else .41f
          bean(pt+Offset(0f,(.75f-h)*r),r*.99f,r*h,Color(0xFFCF814B))
          for(j in -1..1) drawCircle(Color(0xFFFFB56D),r*.097f,pt+Offset(j*.45f,.72f-h+.13f*abs(j))*r)
        }
        if(i==m.chosen && age in 0f.. .48f) for(j in -2..2)
          drawCircle(col,r*.07f,pt+Offset(j*age,-.41f-3f*age+6f*age*age)*r)
      }
    }
    ZooPlace.CLINIC -> {
      drawCircle(cream,r*1.53f,c)
      drawCritter(m.animal,face,r*1.04f,Offset.Zero,blink,if(m.finished).82f else .05f)
      val q=c+Offset(r*1.41f,-.79f*r)
      drawCircle(Color.White,r*.71f,q)
      if (m.finished) drawHeart(q,r*.52f,peach) else care(m.need,q,r*.58f)
      for(i in 0 until m.count) {
        val pt=m.slot(i)
        drawCircle(cream,.92f*r,pt)
        val k=if(m.finished && i==m.chosen) (age*2.8f).coerceIn(0f,1f) else 0f
        care(m.tool(i),pt+(c+Offset(0f,r*.88f)-pt)*k,r*.74f)
      }
    }
    ZooPlace.TALE -> if (m.inOwn) {
      // the family's own page: the photo in its frame, and a round arrow to turn it
      val s=m.photoSize; val at=m.photoSpot; val b=1f+hop*.15f
      if(photo!=null) drawFramedPhoto(photo,at,s*b,1.5f*sin(t*.8f)) else drawPlaceholderFace(at,s*b)
      val n=m.nextSpot+Offset(r*.07f*sin(t*3),0f); clayCircle(n,r*.78f,gold)
      for(d in listOf(-1f,1f)) drawLine(Color.White,n+Offset(-.16f,.34f*d)*r,n+Offset(.24f,0f)*r,r*.15f,StrokeCap.Round)
      for(i in 0 until m.leaves) drawCircle(if(i==m.leaf) gold else cream,.107f*r,Offset(c.x+(i-(m.leaves-1)/2f)*r*.4f,m.h*.69f))
    } else {
      val page=pages[m.page]
      val a=Offset(m.w*.31f,m.h*.41f)
      drawCritter(page.friend,a-Offset(0f,r*hop),r*1.08f,Offset.Zero,blink,.4f+.2f*sin(t*4))
      val b=Offset(m.w*.7f,m.h*.43f-r*.12f*sin(t*3))
      drawCircle(cream.copy(.54f),r*1.17f,b)
      val s=r*(.84f+hop)
      when(page.item) {
        0 -> rotate(36f,b) { bean(b,s*.46f,s*.72f,Color(0xFF995733)); bean(b-Offset(.12f,.1f)*s,s*.14f,s*.41f,Color(0xFFE7AA6C)) }
        1 -> { drawCloud(b-Offset(0f,s*.37f),s*.71f,Color.White)
          for(i in -1..1) bean(b+Offset(i*.41f,.44f+.21f*sin(t*6+i))*s,s*.11f,s*.21f,denim) }
        2 -> bloom(b,s,peach)
        3 -> drawStar(b,s,gold,t*12)
        4 -> { drawHeart(b,s,peach); drawStar(b,.37f*s,cream) }
        else -> { drawCircle(gold,.79f*s,b); drawCircle(cream,.63f*s,b-Offset(.28f,.22f)*s); drawStar(b,.4f*s,peach) }
      }
      if (!m.finished && age > 4f) drawHand(b+Offset(.4f,.36f)*r,.64f*r,.5f+.5f*sin(t*4))
      for(i in 0..2) drawCircle(if(i==m.page%3) gold else cream,.107f*r,Offset(c.x+(i-1)*r*.4f,m.h*.675f))
    }
  }
  if(m.finished) for(i in 0..9) {
    val a=i*.628f+t*.45f
    val o=if(m.place==ZooPlace.TALE && m.inOwn) m.photoSpot else c; val far=if(o==c) 1.72f*r else m.photoSize*.62f
    drawStar(o+Offset(cos(a),sin(a))*(far+.21f*r*sin(t*7+i)),.17f*r,gold,t*40)
  } else if(m.place==ZooPlace.DIG || m.place==ZooPlace.CLINIC) {
    val pt=m.slot(m.target)
    if (t-m.hint<2 || !PlayOptions.adaptive || m.guide.level==0 || age>3)
      drawCircle(cream,r*(1.01f+.05f*sin(t*5)),pt,style=Stroke(r*.075f))
    if (age>4 || t-m.hint<2) drawHand(pt+Offset(.17f,.16f)*r,.62f*r,.5f+.5f*sin(t*5))
  }
  val wide=m.tab(3).x-m.tab(0).x+2.05f*r
  drawRoundRect(spruce.copy(.88f),Offset(c.x-wide/2,m.tab(0).y-1.05f*r),Size(wide,2.1f*r),CornerRadius(1.05f*r))
  for (i in 0..3) {
    val pt=m.tab(i)
    val active=m.place.ordinal==i
    drawCircle(if(active) gold else cream, r*(if(active) .87f else .76f),pt)
    when(i) {
      0 -> zooBadge(pt,.67f*r,t)
      1 -> relic(0,pt,.62f*r,Color(0xFFAD6943))
      2 -> { drawLine(peach,pt-Offset(.37f*r,0f),pt+Offset(.37f*r,0f),.32f*r)
        drawLine(peach,pt-Offset(0f,.37f*r),pt+Offset(0f,.37f*r),.32f*r) }
      3 -> {
        for(j in listOf(-1,1)) rotate(j*7f,pt) {
          drawRoundRect(denim,pt+Offset(if(j<0)-.57f else .025f,-.39f)*r,Size(.54f*r,.84f*r),CornerRadius(.09f*r))
        }
        drawStar(pt,.31f*r,cream)
      }
    }
  }
}
