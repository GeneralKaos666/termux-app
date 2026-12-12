package com.termux.app.ui.settings

import android.os.Bundle
import android.view.View
import androidx.annotation.Keep
import androidx.preference.ListPreference
import androidx.preference.ListPreferenceDialogFragmentCompat
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.recyclerview.widget.RecyclerView
import com.termux.app.ui.theme.shellColors

/**
 * A preference screen whose rows follow the app chrome scheme.
 *
 * The stock fragment colours rows from the activity theme, so a custom chrome palette would only
 * change the window background. This base listens for attached rows and re-tints them whenever the
 * fragment resumes, which covers both scrolling and returning from Appearance.
 */
abstract class ThemedPreferenceFragment : PreferenceFragmentCompat() {

    private val rowStyler = object : RecyclerView.OnChildAttachStateChangeListener {
        override fun onChildViewAttachedToWindow(view: View) {
            if (this@ThemedPreferenceFragment.view == null) return
            PreferenceTheming.applyRow(view, shellColors(requireContext()))
        }

        override fun onChildViewDetachedFromWindow(view: View) = Unit
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        listView.addOnChildAttachStateChangeListener(rowStyler)
        listView.post { applyTheme() }
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
    }

    override fun onDestroyView() {
        if (view != null) listView.removeOnChildAttachStateChangeListener(rowStyler)
        super.onDestroyView()
    }

    @Suppress("DEPRECATION")
    override fun onDisplayPreferenceDialog(preference: Preference) {
        // ListPreference is the only dialog preference these screens use; give it the scheme
        // colours instead of the theme's fixed black/white dialog.
        if (preference is ListPreference && preference.key != null) {
            val dialog = ThemedListPreferenceDialogFragment.newInstance(preference.key)
            dialog.setTargetFragment(this, 0)
            dialog.show(parentFragmentManager, DIALOG_FRAGMENT_TAG)
            return
        }
        super.onDisplayPreferenceDialog(preference)
    }

    private fun applyTheme() {
        if (view == null) return
        PreferenceTheming.applyList(listView, shellColors(requireContext()))
    }

    private companion object {
        const val DIALOG_FRAGMENT_TAG = "androidx.preference.PreferenceFragment.DIALOG"
    }
}

/** The stock list-preference dialog, painted with the chrome scheme after creation. */
@Keep
class ThemedListPreferenceDialogFragment : ListPreferenceDialogFragmentCompat() {

    override fun onStart() {
        super.onStart()
        // The dialog's content is installed by show(); style it once the window exists.
        dialog?.let { PreferenceTheming.applyDialog(it, shellColors(requireContext())) }
    }

    companion object {
        private const val ARG_KEY = "key"

        fun newInstance(key: String): ThemedListPreferenceDialogFragment =
            ThemedListPreferenceDialogFragment().apply {
                arguments = Bundle().apply { putString(ARG_KEY, key) }
            }
    }
}
