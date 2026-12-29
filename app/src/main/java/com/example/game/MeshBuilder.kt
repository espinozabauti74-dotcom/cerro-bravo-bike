package com.example.game

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Interleaved vertex format: x, y, z, nx, ny, nz, r, g, b, matId (10 floats = 40 bytes per vertex).
 */
class MeshBuilder(initialFloats: Int = 24000) {
    private var data = FloatArray(initialFloats)
    var floatCount = 0
        private set
    val vertexCount: Int get() = floatCount / 10

    private fun ensure(additionalFloats: Int) {
        if (floatCount + additionalFloats > data.size) {
            var newSize = data.size * 2
            while (newSize < floatCount + additionalFloats) newSize *= 2
            data = data.copyOf(newSize)
        }
    }

    fun vertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float,
        matId: Float,
    ) {
        ensure(10)
        val i = floatCount
        data[i] = x
        data[i + 1] = y
        data[i + 2] = z
        data[i + 3] = nx
        data[i + 4] = ny
        data[i + 5] = nz
        data[i + 6] = r
        data[i + 7] = g
        data[i + 8] = b
        data[i + 9] = matId
        floatCount = i + 10
    }

    fun quad(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        r: Float, g: Float, b: Float,
        matId: Float,
        nxOverride: Float? = null,
        nyOverride: Float? = null,
        nzOverride: Float? = null,
    ) {
        val ux = x1 - x0
        val uy = y1 - y0
        val uz = z1 - z0
        val vx = x2 - x0
        val vy = y2 - y0
        val vz = z2 - z0
        var nx = nxOverride ?: (uy * vz - uz * vy)
        var ny = nyOverride ?: (uz * vx - ux * vz)
        var nz = nzOverride ?: (ux * vy - uy * vx)
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
        nx /= len; ny /= len; nz /= len

        vertex(x0, y0, z0, nx, ny, nz, r, g, b, matId)
        vertex(x1, y1, z1, nx, ny, nz, r, g, b, matId)
        vertex(x2, y2, z2, nx, ny, nz, r, g, b, matId)

        vertex(x0, y0, z0, nx, ny, nz, r, g, b, matId)
        vertex(x2, y2, z2, nx, ny, nz, r, g, b, matId)
        vertex(x3, y3, z3, nx, ny, nz, r, g, b, matId)
    }

    fun box(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        matId: Float,
        roofColor: FloatArray? = null,
    ) {
        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz
        val rr = roofColor?.get(0) ?: (r * 0.85f)
        val rg = roofColor?.get(1) ?: (g * 0.85f)
        val rb = roofColor?.get(2) ?: (b * 0.85f)

        quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, matId, 0f, 0f, 1f)
        quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, matId, 0f, 0f, -1f)
        quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.92f, g * 0.92f, b * 0.92f, matId, -1f, 0f, 0f)
        quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r * 0.95f, g * 0.95f, b * 0.95f, matId, 1f, 0f, 0f)
        quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, rr, rg, rb, if (roofColor != null) 2f else matId, 0f, 1f, 0f)
    }

    fun cone(
        cx: Float, baseY: Float, cz: Float,
        radius: Float, height: Float,
        r: Float, g: Float, b: Float,
        matId: Float,
        segments: Int = 7,
    ) {
        val step = (2.0 * Math.PI / segments).toFloat()
        val apexY = baseY + height
        for (i in 0 until segments) {
            val a0 = i * step
            val a1 = (i + 1) * step
            val x0 = cx + cos(a0) * radius
            val z0 = cz + sin(a0) * radius
            val x1 = cx + cos(a1) * radius
            val z1 = cz + sin(a1) * radius
            val nx = (cos(a0) + cos(a1)) * 0.5f
            val nz = (sin(a0) + sin(a1)) * 0.5f
            vertex(x0, baseY, z0, nx, 0.45f, nz, r, g, b, matId)
            vertex(x1, baseY, z1, nx, 0.45f, nz, r, g, b, matId)
            vertex(cx, apexY, cz, nx, 0.45f, nz, r * 1.15f, g * 1.15f, b * 1.15f, matId)
        }
    }

    fun segment(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        radius: Float,
        r: Float, g: Float, b: Float,
        matId: Float,
        sides: Int = 6,
    ) {
        val dx = x1 - x0; val dy = y1 - y0; val dz = z1 - z0
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.0001f)
        val ax = dx / len; val ay = dy / len; val az = dz / len
        // Find orthonormal basis (u, v) perpendicular to axis a
        var ux = if (kotlin.math.abs(ay) < 0.9f) 0f else 1f
        var uy = if (kotlin.math.abs(ay) < 0.9f) 1f else 0f
        var uz = 0f
        var px = ay * uz - az * uy
        var py = az * ux - ax * uz
        var pz = ax * uy - ay * ux
        val pLen = sqrt(px * px + py * py + pz * pz).coerceAtLeast(0.0001f)
        px /= pLen; py /= pLen; pz /= pLen
        val qx = ay * pz - az * py
        val qy = az * px - ax * pz
        val qz = ax * py - ay * px

        val step = (2.0 * Math.PI / sides).toFloat()
        for (i in 0 until sides) {
            val a0 = i * step
            val a1 = (i + 1) * step
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val nx0 = px * c0 + qx * s0
            val ny0 = py * c0 + qy * s0
            val nz0 = pz * c0 + qz * s0
            val nx1 = px * c1 + qx * s1
            val ny1 = py * c1 + qy * s1
            val nz1 = pz * c1 + qz * s1
            quad(
                x0 + nx0 * radius, y0 + ny0 * radius, z0 + nz0 * radius,
                x1 + nx0 * radius, y1 + ny0 * radius, z1 + nz0 * radius,
                x1 + nx1 * radius, y1 + ny1 * radius, z1 + nz1 * radius,
                x0 + nx1 * radius, y0 + ny1 * radius, z0 + nz1 * radius,
                r, g, b, matId,
                (nx0 + nx1) * 0.5f, (ny0 + ny1) * 0.5f, (nz0 + nz1) * 0.5f,
            )
        }
    }

    fun cylinderX(
        cx: Float, cy: Float, cz: Float,
        length: Float, radius: Float,
        r: Float, g: Float, b: Float,
        matId: Float,
        segments: Int = 8,
    ) = segment(cx - length * 0.5f, cy, cz, cx + length * 0.5f, cy, cz, radius, r, g, b, matId, segments)

    fun cylinderY(
        cx: Float, y0: Float, y1: Float, cz: Float,
        radius: Float,
        r: Float, g: Float, b: Float,
        matId: Float,
        segments: Int = 8,
    ) = segment(cx, y0, cz, cx, y1, cz, radius, r, g, b, matId, segments)

    /**
     * Realistic bike tire torus with tan-wall sidewalls, dark knobby tread, rim, and spinning spokes!
     */
    fun bikeWheel(
        cx: Float, cy: Float, cz: Float,
        outerRadius: Float,
        tireThickness: Float,
        wheelSpin: Float,
        tanSidewall: Boolean = true,
        segments: Int = 20,
    ) {
        val rimRadius = outerRadius - tireThickness * 0.85f
        val innerRim = rimRadius - 0.022f
        val treadHalfW = tireThickness * 0.52f
        val step = (2.0 * Math.PI / segments).toFloat()

        // Tan-wall or dark rubber sidewall colors
        val swR = if (tanSidewall) 0.58f else 0.10f
        val swG = if (tanSidewall) 0.42f else 0.10f
        val swB = if (tanSidewall) 0.22f else 0.11f

        for (i in 0 until segments) {
            val a0 = i * step + wheelSpin
            val a1 = (i + 1) * step + wheelSpin
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            val ox0 = cy + c0 * outerRadius; val oz0 = cz + s0 * outerRadius
            val ox1 = cy + c1 * outerRadius; val oz1 = cz + s1 * outerRadius
            val rx0 = cy + c0 * rimRadius; val rz0 = cz + s0 * rimRadius
            val rx1 = cy + c1 * rimRadius; val rz1 = cz + s1 * rimRadius
            val ix0 = cy + c0 * innerRim; val iz0 = cz + s0 * innerRim
            val ix1 = cy + c1 * innerRim; val iz1 = cz + s1 * innerRim

            // Alternating tread block darkness for visible spinning motion!
            val knob = if (i % 2 == 0) 0.10f else 0.06f
            // Outer rubber tread crown
            quad(
                cx - treadHalfW, ox0, oz0,
                cx + treadHalfW, ox0, oz0,
                cx + treadHalfW, ox1, oz1,
                cx - treadHalfW, ox1, oz1,
                knob, knob, knob + 0.01f, 0f,
                0f, (c0 + c1) * 0.5f, (s0 + s1) * 0.5f,
            )
            // Left & right tan-wall tire sidewalls!
            quad(
                cx - treadHalfW, rx0, rz0,
                cx - treadHalfW, ox0, oz0,
                cx - treadHalfW, ox1, oz1,
                cx - treadHalfW, rx1, rz1,
                swR, swG, swB, 0f, -1f, 0f, 0f,
            )
            quad(
                cx + treadHalfW, ox0, oz0,
                cx + treadHalfW, rx0, rz0,
                cx + treadHalfW, rx1, rz1,
                cx + treadHalfW, ox1, oz1,
                swR, swG, swB, 0f, 1f, 0f, 0f,
            )
            // Black alloy rim sidewalls
            quad(
                cx - treadHalfW * 0.78f, ix0, iz0,
                cx - treadHalfW * 0.78f, rx0, rz0,
                cx - treadHalfW * 0.78f, rx1, rz1,
                cx - treadHalfW * 0.78f, ix1, iz1,
                0.08f, 0.09f, 0.11f, 5f, -1f, 0f, 0f,
            )
            quad(
                cx + treadHalfW * 0.78f, rx0, rz0,
                cx + treadHalfW * 0.78f, ix0, iz0,
                cx + treadHalfW * 0.78f, ix1, iz1,
                cx + treadHalfW * 0.78f, rx1, rz1,
                0.08f, 0.09f, 0.11f, 5f, 1f, 0f, 0f,
            )
        }
        // Metallic hub & spinning radial spokes
        cylinderX(cx, cy, cz, treadHalfW * 2.1f, 0.026f, 0.65f, 0.68f, 0.72f, 5f, 8)
        for (sp in 0 until 8) {
            val a = sp * (Math.PI / 4.0).toFloat() + wheelSpin
            val ey = cy + cos(a) * innerRim
            val ez = cz + sin(a) * innerRim
            segment(cx, cy, cz, cx, ey, ez, 0.0045f, 0.62f, 0.64f, 0.68f, 5f, 4)
        }
        // Steel brake rotor disc on left side of hub
        val rotorR = innerRim * 0.36f
        for (d in 0 until 8) {
            val a0 = d * (Math.PI / 4.0).toFloat() + wheelSpin
            val a1 = (d + 1) * (Math.PI / 4.0).toFloat() + wheelSpin
            quad(
                cx - treadHalfW * 1.15f, cy, cz,
                cx - treadHalfW * 1.15f, cy + cos(a0) * rotorR, cz + sin(a0) * rotorR,
                cx - treadHalfW * 1.15f, cy + cos(a1) * rotorR, cz + sin(a1) * rotorR,
                cx - treadHalfW * 1.15f, cy, cz,
                0.76f, 0.78f, 0.80f, 5f, -1f, 0f, 0f,
            )
        }
    }

    fun toFloatBuffer(): FloatBuffer {
        val buf = ByteBuffer.allocateDirect(floatCount * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        buf.put(data, 0, floatCount)
        buf.position(0)
        return buf
    }
}
