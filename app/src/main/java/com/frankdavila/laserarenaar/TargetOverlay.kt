package com.frankdavila.laserarenaar

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

class TargetOverlay(context:Context):View(context){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c:Canvas){
        super.onDraw(c)
        val x=width/2f;val y=height/2f;val d=resources.displayMetrics.density;val r=17*d
        p.color=0xFF36D9E8.toInt();p.style=Paint.Style.STROKE;p.strokeWidth=2*d
        c.drawCircle(x,y,r,p);c.drawCircle(x,y,3*d,p)
        c.drawLine(x-34*d,y,x-22*d,y,p);c.drawLine(x+22*d,y,x+34*d,y,p)
        c.drawLine(x,y-34*d,x,y-22*d,p);c.drawLine(x,y+22*d,x,y+34*d,p)
        p.style=Paint.Style.FILL;p.color=0xCC101820.toInt()
        c.drawRoundRect(x-100*d,y+42*d,x+100*d,y+66*d,7*d,7*d,p)
        p.color=0xFF45E08A.toInt();p.textSize=10*d;p.textAlign=Paint.Align.CENTER
        c.drawText("MIRA · OBJETIVO AÚN NO VALIDADO",x,y+58*d,p)
    }
}
