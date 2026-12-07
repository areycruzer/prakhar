package org.prakhar.field

import kotlin.math.abs
import kotlin.math.hypot

data class XY(val x: Double, val y: Double) {
    fun distance(other: XY) = hypot(x-other.x,y-other.y)
}

class FloorCalibration private constructor(private val matrix: DoubleArray, private val width: Double, private val depth: Double) {
    fun ground(p: XY): XY? {
        val d=matrix[6]*p.x+matrix[7]*p.y+1
        if (abs(d)<1e-8) return null
        return XY((matrix[0]*p.x+matrix[1]*p.y+matrix[2])/d,(matrix[3]*p.x+matrix[4]*p.y+matrix[5])/d)
            .takeIf { it.x.isFinite() && it.y.isFinite() }
    }
    fun within(p: XY): XY? = ground(p)?.takeIf { it.x in -.01..width+.01 && it.y in -.01..depth+.01 }
    fun midpointError(p: XY): Double? = ground(p)?.distance(XY(width/2,depth/2))

    companion object {
        fun fit(corners: List<XY>, width: Double, depth: Double): FloorCalibration? {
            if(corners.size!=4 || !(width in .1..40.0) || !(depth in .1..40.0)) return null
            val cross = corners.indices.map { i ->
                val a=corners[i]; val b=corners[(i+1)%4]; val c=corners[(i+2)%4]
                (b.x-a.x)*(c.y-b.y) - (b.y-a.y)*(c.x-b.x)
            }
            if (!(cross.all { it > .001 } || cross.all { it < -.001 })) return null
            val meters=listOf(XY(0.0,0.0),XY(width,0.0),XY(width,depth),XY(0.0,depth))
            val equations=Array(8) { i ->
                val (x,y)=corners[i/2]
                val (u,v)=meters[i/2]
                if(i%2==0) doubleArrayOf(x,y,1.0,0.0,0.0,0.0,-u*x,-u*y,u)
                else doubleArrayOf(0.0,0.0,0.0,x,y,1.0,-v*x,-v*y,v)
            }
            for (column in 0..7) {
                val pivot=(column..7).maxBy { abs(equations[it][column]) }
                val row=equations[pivot]
                equations[pivot]=equations[column]
                equations[column]=row
                val divisor=row[column]
                if(abs(divisor)<1e-8) return null
                for(j in column..8) row[j]/=divisor
                for(i in 0..7) {
                    if(i==column) continue
                    val m=equations[i][column]
                    for(j in column..8) equations[i][j]-=m*row[j]
                }
            }
            return FloorCalibration(DoubleArray(8) { equations[it][8] }, width, depth)
        }
    }
}
