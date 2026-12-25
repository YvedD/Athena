package be.npmiddenkust.athena

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.google.android.material.progressindicator.CircularProgressIndicator

internal object ProgressDialogHelper {
    fun show(context: Context, message: CharSequence): AlertDialog {
        val density = context.resources.displayMetrics.density
        val padding = (20 * density).toInt()
        val indicatorSize = (40 * density).toInt()
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padding, padding, padding, padding)
        }
        content.addView(CircularProgressIndicator(context).apply {
            isIndeterminate = true
            setIndicatorColor(ContextCompat.getColor(context, R.color.vt5_glass_cyan_bright))
            layoutParams = LinearLayout.LayoutParams(indicatorSize, indicatorSize)
        })
        content.addView(TextView(context).apply {
            text = message
            setTextColor(ContextCompat.getColor(context, R.color.vt5_glass_title_text))
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginStart = (16 * density).toInt()
            }
        })

        return AlertDialog.Builder(context)
            .setView(content)
            .setCancelable(false)
            .create()
            .also { dialog ->
                dialog.show()
                dialog.window?.setBackgroundDrawableResource(R.drawable.bg_vt5_glass_dialog)
            }
    }
}
