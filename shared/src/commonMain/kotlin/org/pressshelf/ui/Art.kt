package org.pressshelf.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

internal enum class Icon(val data: String) {
    Theme("M12 3a9 9 0 1 1-9 9 9 9 0 0 1 9-9Zm0 0v18M16 7v10M19 10v4"),
    Find("M10.5 3a7.5 7.5 0 1 1 0 15a7.5 7.5 0 1 1 0-15M16 16l5 5"),
    Saved("M5 21V5q0-2 2-2h10q2 0 2 2v16l-7-4.5Z"),
    Handout("M6 2h8l5 5v13q0 2-2 2H6q-2 0-2-2V4q0-2 2-2ZM14 2v6h5M8 12h7M8 16h5"),
    Sources("M4 4v16M8 4v16M13 4l6 16M12.5 5l4-1 5 15-4 1"),
    Add("M12 4v16M4 12h16"),
    Close("M6 6l12 12M18 6L6 18"),
    Check("M4 12l5 5L20 6"),
    Refresh("M20 10a8.5 8.5 0 0 0-15-3L3 10M3 4v6h6M4 14a8.5 8.5 0 0 0 15 3l2-3M21 20v-6h-6"),
    Export("M12 3v12M7 10l5 5 5-5M4 15v4q0 2 2 2h12q2 0 2-2v-4"),
    Import("M12 15V3M7 8l5-5 5 5M4 15v4q0 2 2 2h12q2 0 2-2v-4"),
    External("M10 5H5q-2 0-2 2v12q0 2 2 2h12q2 0 2-2v-5M13 3h8v8M21 3L10 14"),
    Back("M20 12H4M11 5l-7 7 7 7"),
    Right("M9 5l7 7-7 7"),
    Down("M5 9l7 7 7-7"),
    Filter("M3 7h6m5 0h7M3 17h10m5 0h3M9 7a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0M13 17a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0"),
    Lock("M7 10V7a5 5 0 0 1 10 0v3M6 10h12q2 0 2 2v7q0 2-2 2H6q-2 0-2-2v-7q0-2 2-2M12 14v3"),
    Trash("M3 6h18M6 6l1 15h10l1-15M9 6V3h6v3M10 10v7M14 10v7"),
    Book("M12 6Q7 3 2 5v14q5-2 10 1 5-3 10-1V5q-5-2-10 1v14"),
}

@Composable
internal fun Glyph(icon: Icon, color: Color = Ink, size: Int = 20) {
    val shape = remember(icon) { PathParser().parsePathString(icon.data).toPath() }
    Canvas(Modifier.size(size.dp)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            drawPath(shape, color, style = Stroke(1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun BrandMark(size: Int = 38) {
    val accent = Accent
    val onAccent = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onPrimary
    Canvas(Modifier.size(size.dp)) {
        scale(this.size.width / 40f, pivot = Offset.Zero) {
            drawRoundRect(accent, size = Size(40f, 40f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(11f))
            drawPath(Path().apply {
                moveTo(7f, 9f)
                quadraticTo(14f, 9f, 19f, 13f)
                lineTo(19f, 31f)
                quadraticTo(14f, 27f, 7f, 27f)
                close()
            }, onAccent)
            drawPath(Path().apply {
                moveTo(33f, 9f)
                quadraticTo(26f, 9f, 21f, 13f)
                lineTo(21f, 31f)
                quadraticTo(26f, 27f, 33f, 27f)
                close()
            }, onAccent.copy(alpha = 0.8f))
            drawPath(PathParser().parsePathString("M25 9h5v13l-2.5-2-2.5 2Z").toPath(), Apricot)
        }
    }
}

/** A small still life for the empty library. The same drawing scales with the window. */
@Composable
internal fun BookArt(modifier: Modifier) {
    val accent = Accent
    val highlight = Highlight
    val ink = Ink
    Canvas(modifier) {
        scale(size.width / 300f, pivot = Offset.Zero) {
            fun paint(d: String, c: Color) = drawPath(PathParser().parsePathString(d).toPath(), c)
            fun line(d: String, c: Color, w: Float = 2f) = drawPath(
                PathParser().parsePathString(d).toPath(), c,
                style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawCircle(highlight, 83f, Offset(149f, 95f))
            drawCircle(Color(0xFFF6C977), 22f, Offset(225f, 44f))
            drawOval(Color(0xFFD6E7E0), Offset(32f, 155f), Size(238f, 18f))
            paint("M60 136Q10 114 29 80Q66 84 60 136", Color(0xFF6CB39D))
            paint("M62 123Q39 68 65 53Q88 85 62 123", Color(0xFF297864))
            line("M67 153L43 100M60 130L64 81", accent)
            paint("M218 144Q228 85 274 83Q269 126 218 144", Color(0xFF77B69B))
            line("M210 152L258 100M226 134L251 128", accent)
            paint("M54 145L42 93Q43 89 48 89L144 104L247 90Q254 88 252 96L238 151Q199 143 158 161H135Q97 144 54 150Z", ink)
            paint("M61 142L49 80Q101 74 146 104L146 155Q106 133 61 142", Color(0xFFF7EBD6))
            paint("M148 155L148 100Q180 77 246 78L233 143Q191 136 148 155", Color(0xFFEEDAB9))
            paint("M70 132L58 62Q112 63 147 95L147 152Q111 126 70 132", Color.White)
            paint("M147 95Q187 57 237 62L226 132Q179 128 147 152Z", Color(0xFFFFF9EE))
            line("M147 95V152M73 82Q108 87 132 103M76 94Q106 98 129 113M78 106Q97 109 111 116", Color(0xFF9CC6B6), 2.7f)
            line("M163 106Q192 85 218 84M163 117Q191 98 215 97M163 128Q188 112 204 111", Color(0xFFC8AC80), 2.7f)
            paint("M195 68L209 65L204 145L197 138L190 148Z", Apricot)
            line("M109 44l1-12M122 52l10-11M93 53l-10-8M259 55v14M252 62h14", accent, 3f)
        }
    }
}
