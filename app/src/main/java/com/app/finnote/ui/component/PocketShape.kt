package com.app.finnote.ui.component

import android.graphics.Path

/** Bentuk kantong tempel: bahu membulat, sisi lurus, dasar meruncing lembut. */
object PocketShape {
    fun build(out: Path, x: Float, y: Float, w: Float, h: Float, r: Float): Path {
        out.reset()
        out.moveTo(x + r, y)
        out.lineTo(x + w - r, y)
        out.quadTo(x + w, y, x + w, y + r)
        out.lineTo(x + w, y + h * 0.591f)
        out.cubicTo(x + w, y + h * 0.773f, x + w * 0.75f, y + h * 0.955f, x + w / 2f, y + h)
        out.cubicTo(x + w * 0.25f, y + h * 0.955f, x, y + h * 0.773f, x, y + h * 0.591f)
        out.lineTo(x, y + r)
        out.quadTo(x, y, x + r, y)
        out.close()
        return out
    }
}
