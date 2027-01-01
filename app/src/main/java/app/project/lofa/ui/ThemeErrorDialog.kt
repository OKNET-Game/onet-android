package app.project.lofa.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import app.project.lofa.R
import app.project.lofa.theme.ThemeImageError

/** Dialog error bergaya Figma S14 (storage penuh / file gambar korup). */
object ThemeErrorDialog {

    fun show(
        context: Context,
        error: ThemeImageError,
        onDismiss: (() -> Unit)? = null,
    ) {
        val (titleRes, bodyRes) = when (error) {
            ThemeImageError.STORAGE_FULL ->
                R.string.s14_storage_full_title to R.string.s14_storage_full_body
            ThemeImageError.CORRUPT_IMAGE ->
                R.string.s14_corrupt_title to R.string.s14_corrupt_body
        }
        showCustom(
            context = context,
            title = context.getString(titleRes),
            body = context.getString(bodyRes),
            onDismiss = onDismiss,
        )
    }

    fun showCustom(
        context: Context,
        title: String,
        body: String,
        onDismiss: (() -> Unit)? = null,
    ) {
        val d = context.resources.displayMetrics.density
        val dialog = Dialog(context)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val boldFont = ResourcesCompat.getFont(context, R.font.inter_bold) ?: Typeface.DEFAULT_BOLD
        val regularFont = ResourcesCompat.getFont(context, R.font.inter) ?: Typeface.DEFAULT

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_dialog)
            setPadding((22 * d).toInt(), (18 * d).toInt(), (22 * d).toInt(), (18 * d).toInt())
        }

        val tvTitle = TextView(context).apply {
            text = title
            textSize = 17f
            typeface = boldFont
            setTextColor(ContextCompat.getColor(context, R.color.ok_on_surface))
        }

        val tvBody = TextView(context).apply {
            text = body
            textSize = 13f
            typeface = regularFont
            setTextColor(ContextCompat.getColor(context, R.color.ok_on_surface_muted))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = (8 * d).toInt() }
        }

        val btnOk = TextView(context).apply {
            text = context.getString(R.string.s14_ok)
            textSize = 13f
            typeface = boldFont
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(context, R.color.ok_on_primary))
            setBackgroundResource(R.drawable.bg_s13_save_button)
            setPadding(0, 0, 0, (3 * d).toInt())
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams((108 * d).toInt(), (43 * d).toInt()).apply {
                gravity = Gravity.END
                topMargin = (16 * d).toInt()
            }
            setOnClickListener { dialog.dismiss() }
        }

        card.addView(tvTitle)
        card.addView(tvBody)
        card.addView(btnOk)

        dialog.setContentView(card)
        dialog.window?.setLayout((360 * d).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        dialog.setOnDismissListener { onDismiss?.invoke() }
        dialog.show()
    }
}
