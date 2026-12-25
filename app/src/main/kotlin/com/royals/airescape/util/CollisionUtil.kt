package com.royals.airescape.util

object CollisionUtil {

    /**
     * Returns true if two circles overlap.
     */
    fun circleCircle(pos1: Vector2, r1: Float, pos2: Vector2, r2: Float): Boolean {
        val distSq = (pos1.x - pos2.x) * (pos1.x - pos2.x) +
                      (pos1.y - pos2.y) * (pos1.y - pos2.y)
        val radiiSum = r1 + r2
        return distSq <= radiiSum * radiiSum
    }

    /**
     * Returns true if a point lies inside (or on the edge of) a circle.
     */
    fun pointInCircle(point: Vector2, center: Vector2, radius: Float): Boolean {
        val distSq = (point.x - center.x) * (point.x - center.x) +
                      (point.y - center.y) * (point.y - center.y)
        return distSq <= radius * radius
    }

    /**
     * Returns the shortest squared distance from [point] to the line segment [segStart]..[segEnd].
     */
    fun distanceSqPointToSegment(point: Vector2, segStart: Vector2, segEnd: Vector2): Float {
        val dx = segEnd.x - segStart.x
        val dy = segEnd.y - segStart.y
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 0f) {
            val px = point.x - segStart.x
            val py = point.y - segStart.y
            return px * px + py * py
        }
        val t = (((point.x - segStart.x) * dx + (point.y - segStart.y) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = segStart.x + t * dx
        val projY = segStart.y + t * dy
        val distX = point.x - projX
        val distY = point.y - projY
        return distX * distX + distY * distY
    }

    /**
     * Returns true if the line segment [segStart]..[segEnd] intersects (or is within [radius] of)
     * a circle centered at [circleCenter].
     */
    fun segmentCircle(segStart: Vector2, segEnd: Vector2, circleCenter: Vector2, radius: Float): Boolean {
        return distanceSqPointToSegment(circleCenter, segStart, segEnd) <= radius * radius
    }
}
