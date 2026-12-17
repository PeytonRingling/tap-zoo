package com.peyton.toddlergame

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*

/** Unit coordinates keep the same silhouettes in the menu, thought bubble and play field. */
internal fun DrawScope.drawFood(k: FoodKind, c: Offset, r: Float, rot: Float = 0f) {
  if (r <= 0f) return
  withTransform({ translate(c.x,c.y); rotate(rot,Offset.Zero); scale(r,r,Offset.Zero) }) {
    val brown = Color(0xFF804626)
    val light = Color(0xAAFFFFFF)
    fun line(x:Float,y:Float,u:Float,v:Float,w:Float,col:Color) =
      drawLine(col,Offset(x,y),Offset(u,v),w,StrokeCap.Round)
    fun shade(first:Color,last:Color) = softRadial(listOf(first,last),Offset(-.33f,-.32f),1.24f)
    fun leaf() {
      drawPath(Path().apply {
        moveTo(0f,-.62f); quadraticBezierTo(.1f,-1.2f,.76f,-.99f)
        quadraticBezierTo(.56f,-.49f,0f,-.62f)
      }, Color(0xFF219B56))
      line(.06f,-.66f,.51f,-.91f,.05f,Pal.lime)
    }
    drawOval(Color(0x19893222),Offset(-.69f,.84f),Size(1.38f,.18f))
    when(k) {
      FoodKind.APPLE -> {
        line(0f,-.42f,-.1f,-.99f,.13f,brown)
        leaf()
        drawPath(Path().apply {
          moveTo(0f,-.52f)
          cubicTo(-1.18f,-1.06f,-1.04f,.78f,-.34f,.89f)
          quadraticBezierTo(0f,.8f,.34f,.89f)
          cubicTo(1.04f,.78f,1.18f,-1.06f,0f,-.52f)
        },shade(Color(0xFFFF7761),Color(0xFFC50B38)))
        line(-.54f,-.16f,-.45f,-.28f,.16f,light)
        drawCircle(light,.053f,Offset(-.59f,.05f))
      }
      FoodKind.BANANA -> {
        line(.54f,-.51f,.44f,-.93f,.2f,Color(0xFF8ABF38))
        line(.34f,-.91f,.51f,-.97f,.1f,brown)
        drawPath(Path().apply {
          moveTo(.39f,-.67f)
          cubicTo(.28f,.01f,-.17f,.41f,-.89f,.38f)
          lineTo(-.93f,.51f)
          cubicTo(-.2f,1.33f,1.19f,.49f,.66f,-.71f)
          close()
        },Brush.verticalGradient(listOf(Pal.lime,Color(0xFFFFEA56),Color(0xFFF49B13)),-.78f,.84f))
        drawPath(Path().apply { moveTo(-.62f,.52f); quadraticBezierTo(.39f,.66f,.54f,-.42f) },
          Color(0xFFFFF4A3),style=Stroke(.087f,cap=StrokeCap.Round))
        line(-.9f,.39f,-.95f,.5f,.11f,brown)
      }
      FoodKind.LEMON -> {
        leaf()
        rotate(-24f,Offset.Zero) {
          drawPath(Path().apply {
            moveTo(-1f,0f)
            for (s in listOf(1f,-1f)) {
              cubicTo(-.93f*s,-.29f*s,-.8f*s,-.09f*s,-.66f*s,-.39f*s)
              cubicTo(-.35f*s,-.91f*s,.51f*s,-.77f*s,.76f*s,-.22f*s)
              quadraticBezierTo(.99f*s,-.15f*s,s,0f)
            }
          },shade(Color(0xFFFFFB79),Color(0xFFF6B000)))
          line(-.36f,-.32f,-.13f,-.38f,.13f,light)
          repeat(4) { drawCircle(Color(0xFFE5A40A),.034f,Offset(.18f+it*.1f,.28f-it%2*.13f)) }
        }
      }
      FoodKind.CARROT -> rotate(32f,Offset.Zero) {
        for(i in -1..1) line(0f,-.41f,i*.39f,if(i==0) -1.08f else -.88f,.21f,if(i==0) Pal.lime else Pal.mint)
        drawPath(Path().apply {
          moveTo(0f,1.07f)
          cubicTo(-.2f,1.07f,-.64f,-.31f,-.4f,-.49f)
          quadraticBezierTo(0f,-.77f,.4f,-.49f)
          cubicTo(.64f,-.31f,.2f,1.07f,0f,1.07f)
        },shade(Color(0xFFFFBB42),Color(0xFFF45813)))
        line(-.26f,-.31f,-.22f,-.03f,.09f,light)
        repeat(4) { val x = (.4f-.05f*it)*(if(it%2==0) 1 else -1)
          line(x,-.22f+.25f*it,x*.46f,-.21f+.25f*it,.06f,Color(0xFFD95312)) }
      }
      FoodKind.CAKE -> {
        drawPath(Path().apply { moveTo(-.75f,0f); lineTo(.75f,0f); lineTo(.53f,.86f); lineTo(-.53f,.86f); close() },
          shade(Pal.pink,Pal.grape))
        for(i in -2..2) line(i*.26f,.15f,i*.19f,.77f,.075f,Color(0x99FFCCEA))
        for(i in -1..1) drawCircle(Color(0xFFFFE5DC),.34f,Offset(i*.47f,-.09f))
        drawCircle(Color(0xFFFFF7ED),.46f,Offset(0f,-.34f))
        for(i in -2..2) line(i*.26f,-.14f,i*.26f+.06f,-.24f,.07f,Pal.vivid[i+2])
        drawCircle(Pal.coral,.2f,Offset(0f,-.81f))
        drawCircle(light,.05f,Offset(-.07f,-.88f))
      }
    }
  }
}
