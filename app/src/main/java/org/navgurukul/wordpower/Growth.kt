package org.navgurukul.wordpower

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.content.FileProvider
import org.navgurukul.wordpower.domain.Growth
import org.navgurukul.wordpower.domain.Share
import java.io.File

/** Shares a picture card plus a text with a Play link, through Android's share sheet. */
object Sharer {
    const val W = 1080
    const val H = 1350

    fun share(ctx: Context, s: Share): Boolean {
        val uri = runCatching { saveCard(ctx, s) }.getOrNull()
        val send = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, s.text)
            if (uri != null) {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else type = "text/plain"
        }
        val chooser = Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { ctx.startActivity(chooser) }.isSuccess
    }

    fun saveCard(ctx: Context, s: Share): Uri {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, "wordpower-${s.kind}-${System.currentTimeMillis()}.png")
        val bmp = render(ctx, s)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", f)
    }

    /** The card, in Ella's look: her purple, a white panel, Baloo 2 for the title and Synonym for the rest. */
    fun render(ctx: Context, s: Share): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val purple = 0xFF9347DD.toInt(); val lilac = 0xFFEDE2FA.toInt(); val ink = 0xFF262626.toInt(); val muted = 0x9E262626.toInt()
        val display = runCatching { ResourcesCompat.getFont(ctx, R.font.baloo2_extrabold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val body = runCatching { ResourcesCompat.getFont(ctx, R.font.synonym_semibold) }.getOrNull() ?: Typeface.DEFAULT
        val bodyBold = runCatching { ResourcesCompat.getFont(ctx, R.font.synonym_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        c.drawColor(purple)

        // white panel
        val panel = RectF(70f, 150f, W - 70f, H - 230f)
        c.drawRoundRect(panel, 72f, 72f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })

        // the picture on a lilac disc
        c.drawCircle(W / 2f, panel.top + 250f, 160f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lilac })
        val emoji = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 170f; textAlign = Paint.Align.CENTER }
        c.drawText(s.emoji, W / 2f, panel.top + 310f, emoji)

        // title + subtitle, wrapped and centred
        var y = panel.top + 450f
        y += block(c, s.title, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = if (s.title.length > 18) 84f else 104f; typeface = display }, y, 3)
        y += 20f
        block(c, s.subtitle, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = muted; textSize = 48f; typeface = body }, y, 3)

        // purple pill at the bottom of the panel
        val pill = RectF(panel.left + 90f, panel.bottom - 170f, panel.right - 90f, panel.bottom - 64f)
        c.drawRoundRect(pill, 53f, 53f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = purple })
        val pillText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 44f; typeface = bodyBold; textAlign = Paint.Align.CENTER }
        c.drawText("Learn English words with me", W / 2f, pill.centerY() + 15f, pillText)

        // brand footer
        val icon = ContextCompat.getDrawable(ctx, R.mipmap.ic_launcher)
        val iconSize = 120
        val footY = H - 175
        val name = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 66f; typeface = display }
        val tag = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); textSize = 38f; typeface = body }
        val textW = maxOf(name.measureText("Word Power"), tag.measureText("Free on Google Play"))
        val startX = ((W - iconSize - 32 - textW) / 2f).toInt()
        icon?.setBounds(startX, footY, startX + iconSize, footY + iconSize); icon?.draw(c)
        c.drawText("Word Power", startX + iconSize + 32f, footY + 62f, name)
        c.drawText("Free on Google Play", startX + iconSize + 32f, footY + 108f, tag)
        return bmp
    }

    private fun block(c: Canvas, text: String, p: TextPaint, top: Float, maxLines: Int): Float {
        val width = W - 260
        val l = StaticLayout.Builder.obtain(text, 0, text.length, p, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(maxLines).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
        c.save(); c.translate(130f, top); l.draw(c); c.restore()
        return l.height.toFloat()
    }
}

/** Play Store rating: the in-app review sheet, and a plain link to the store page. */
object Rating {
    fun openStore(ctx: Context) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${Growth.APP_ID}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(market) }.isFailure) {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${Growth.APP_ID}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
