package be.npmiddenkust.athena

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox

object WhatsNewDialogHelper {

    fun show(
        activity: Activity,
        isLatestDismissed: Boolean,
        onDismissedChanged: (Boolean) -> Unit,
        onDialogDismissed: () -> Unit
    ): Dialog {
        val releases = WhatsNewCatalog.releases
        val latestRelease = WhatsNewCatalog.latest

        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val inflater = LayoutInflater.from(activity)
        val content = inflater.inflate(R.layout.dialog_whats_new, null, false)

        val spinner = content.findViewById<Spinner>(R.id.spinner_whats_new_version)
        val scrollView = content.findViewById<ScrollView>(R.id.whats_new_scroll)
        val dateText = content.findViewById<TextView>(R.id.whats_new_release_date)
        val latestPill = content.findViewById<TextView>(R.id.whats_new_latest_pill)
        val introText = content.findViewById<TextView>(R.id.whats_new_intro)
        val primaryHeader = content.findViewById<TextView>(R.id.whats_new_primary_header)
        val primaryContainer = content.findViewById<LinearLayout>(R.id.whats_new_primary_container)
        val earlierHeader = content.findViewById<TextView>(R.id.whats_new_earlier_header)
        val earlierContainer = content.findViewById<LinearLayout>(R.id.whats_new_earlier_container)
        val openProtocolPdfButton =
            content.findViewById<MaterialButton>(R.id.btn_whats_new_open_protocol_pdf)
        val dontShowAgain = content.findViewById<MaterialCheckBox>(R.id.cb_whats_new_dont_show_again)
        val closeButton = content.findViewById<MaterialButton>(R.id.btn_whats_new_close)

        openProtocolPdfButton.setOnClickListener { button ->
            ProtocolDocumentOpener.open(activity, button)
        }

        fun bindRelease(release: WhatsNewRelease) {
            dateText.text = release.dateLabel
            latestPill.visibility = if (release.id == latestRelease.id) View.VISIBLE else View.GONE
            introText.text = release.intro

            primaryHeader.text = release.highlightsHeader
                ?: activity.getString(R.string.whats_new_section_highlights)
            populateFeatureCards(inflater, primaryContainer, release.highlights)

            if (release.earlierHighlights.isNotEmpty()) {
                earlierHeader.visibility = View.VISIBLE
                earlierContainer.visibility = View.VISIBLE
                populateFeatureCards(inflater, earlierContainer, release.earlierHighlights)
            } else {
                earlierHeader.visibility = View.GONE
                earlierContainer.visibility = View.GONE
                earlierContainer.removeAllViews()
            }

            scrollView.post { scrollView.scrollTo(0, 0) }
        }

        val adapter = object : ArrayAdapter<WhatsNewRelease>(
            activity,
            R.layout.item_whats_new_spinner,
            releases
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView
                    ?: inflater.inflate(R.layout.item_whats_new_spinner, parent, false)
                val release = getItem(position)
                view.findViewById<TextView>(R.id.whats_new_spinner_title).text =
                    release?.versionLabel.orEmpty()
                return view
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView
                    ?: inflater.inflate(R.layout.item_whats_new_spinner_dropdown, parent, false)
                val release = getItem(position) ?: return view
                val titleView = view.findViewById<TextView>(R.id.whats_new_dropdown_title)
                val subtitleView = view.findViewById<TextView>(R.id.whats_new_dropdown_subtitle)
                titleView.text = release.versionLabel
                subtitleView.text = if (release.id == latestRelease.id) {
                    activity.getString(R.string.whats_new_dropdown_latest_suffix, release.dateLabel)
                } else {
                    release.dateLabel
                }
                val isSelected = spinner.selectedItemPosition == position
                view.setBackgroundColor(
                    if (isSelected) {
                        ContextCompat.getColor(activity, R.color.vt5_glass_tile_recent_bg)
                    } else {
                        Color.TRANSPARENT
                    }
                )
                return view
            }
        }
        spinner.adapter = adapter
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                releases.getOrNull(position)?.let(::bindRelease)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        bindRelease(latestRelease)

        dontShowAgain.isChecked = isLatestDismissed
        dontShowAgain.setOnCheckedChangeListener { _, isChecked ->
            onDismissedChanged(isChecked)
        }
        closeButton.setOnClickListener {
            onDismissedChanged(dontShowAgain.isChecked)
            dialog.dismiss()
        }

        dialog.setContentView(content)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnDismissListener { onDialogDismissed() }

        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val metrics = activity.resources.displayMetrics
            val maxWidth = minOf(
                (metrics.widthPixels * 0.92f).toInt(),
                (520 * metrics.density).toInt()
            )
            val maxHeight = (metrics.heightPixels * 0.86f).toInt()
            setLayout(maxWidth, maxHeight)
        }

        dialog.show()
        return dialog
    }

    private fun populateFeatureCards(
        inflater: LayoutInflater,
        container: LinearLayout,
        items: List<WhatsNewItem>
    ) {
        container.removeAllViews()
        val context = container.context
        items.forEachIndexed { index, item ->
            val card = inflater.inflate(R.layout.item_whats_new_feature, container, false)
            val titleView = card.findViewById<TextView>(R.id.whats_new_item_title)
            val badgeView = card.findViewById<TextView>(R.id.whats_new_item_badge)
            val descView = card.findViewById<TextView>(R.id.whats_new_item_description)
            val exampleView = card.findViewById<TextView>(R.id.whats_new_item_example)

            titleView.text = item.title
            descView.text = item.description

            when (item.badge) {
                WhatsNewBadge.NEW -> {
                    badgeView.visibility = View.VISIBLE
                    badgeView.setText(R.string.whats_new_badge_new)
                    badgeView.setBackgroundResource(R.drawable.bg_vt5_glass_badge_new)
                    badgeView.setTextColor(ContextCompat.getColor(context, R.color.vt5_green))
                }
                WhatsNewBadge.IMPROVED -> {
                    badgeView.visibility = View.VISIBLE
                    badgeView.setText(R.string.whats_new_badge_improved)
                    badgeView.setBackgroundResource(R.drawable.bg_vt5_glass_badge_improved)
                    badgeView.setTextColor(ContextCompat.getColor(context, R.color.vt5_glass_cyan_bright))
                }
                WhatsNewBadge.BASE -> {
                    badgeView.visibility = View.VISIBLE
                    badgeView.setText(R.string.whats_new_badge_base)
                    badgeView.setBackgroundResource(R.drawable.bg_vt5_glass_badge_base)
                    badgeView.setTextColor(ContextCompat.getColor(context, R.color.vt5_glass_subtitle_text))
                }
                null -> {
                    badgeView.visibility = View.GONE
                }
            }

            if (!item.example.isNullOrBlank()) {
                exampleView.visibility = View.VISIBLE
                exampleView.text = item.example
            } else {
                exampleView.visibility = View.GONE
            }

            if (index == items.lastIndex) {
                (card.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin = 0
            }
            container.addView(card)
        }
    }
}
