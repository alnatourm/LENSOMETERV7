package com.example.analysis

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * First-order (thin lens, pinhole camera) power from dot correspondences.
 *
 * ref  = dot positions without the lens
 * lens = the SAME dots, same order, seen through the lens (only dots inside the lens)
 * The phone and target must not move and focus must be locked between captures.
 * Result is uncalibrated: verify against known trial lenses.
 */
object DeflectometryPower {

    data class Rx(val sphere: Double, val cylinder: Double, val axisDeg: Double, val rmsPx: Double)

    fun solve(
        ref: List<Pair<Double, Double>>,
        lens: List<Pair<Double, Double>>,
        cameraToLensM: Double,
        lensToTargetM: Double
    ): Rx? {
        val n = ref.size
        if (n < 6 || n != lens.size || cameraToLensM <= 0 || lensToTargetM <= 0) return null

        // Fit lens = A * ref + t by least squares on centred coordinates
        val rx = ref.sumOf { it.first } / n
        val ry = ref.sumOf { it.second } / n
        val lx = lens.sumOf { it.first } / n
        val ly = lens.sumOf { it.second } / n
        var sxx = 0.0; var sxy = 0.0; var syy = 0.0
        var uxx = 0.0; var uxy = 0.0; var vyx = 0.0; var vyy = 0.0
        for (i in 0 until n) {
            val x = ref[i].first - rx
            val y = ref[i].second - ry
            val u = lens[i].first - lx
            val v = lens[i].second - ly
            sxx += x * x; sxy += x * y; syy += y * y
            uxx += u * x; uxy += u * y; vyx += v * x; vyy += v * y
        }
        val d = sxx * syy - sxy * sxy
        if (abs(d) < 1e-9) return null
        val a = (uxx * syy - uxy * sxy) / d
        val b = (uxy * sxx - uxx * sxy) / d
        val c = (vyx * syy - vyy * sxy) / d
        val e = (vyy * sxx - vyx * sxy) / d

        var err = 0.0
        for (i in 0 until n) {
            val x = ref[i].first - rx
            val y = ref[i].second - ry
            val du = lens[i].first - lx - (a * x + b * y)
            val dv = lens[i].second - ly - (c * x + e * y)
            err += du * du + dv * dv
        }

        // P = k * (I - A^-1), symmetrised
        val det = a * e - b * c
        if (abs(det) < 1e-9) return null
        val k = (cameraToLensM + lensToTargetM) / (cameraToLensM * lensToTargetM)
        val p11 = k * (1 - e / det)
        val p22 = k * (1 - a / det)
        val p12 = k * (b + c) / (2 * det)

        val mean = (p11 + p22) / 2
        val half = hypot((p11 - p22) / 2, p12)

        // Minus-cylinder form. Axis = meridian of the sphere (more plus) power.
        // Image y points down, so it is negated for the optical convention.
        var axis = Math.toDegrees(0.5 * atan2(-2 * p12, p11 - p22))
        if (axis <= 0) axis += 180.0

        return Rx(mean + half, -2 * half, axis, kotlin.math.sqrt(err / n))
    }
}
