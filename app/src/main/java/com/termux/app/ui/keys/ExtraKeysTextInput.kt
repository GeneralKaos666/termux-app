// The inflated extra-key views are the root of their AndroidView hosts, so there is no parent
// to attach to and no layout params to resolve from one.
@file:SuppressLint("InflateParams")

package com.termux.app.ui.keys

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.graphics.drawable.Drawable
import android.text.Editable
import android.text.TextWatcher
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.widget.EditText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toDrawable
import com.termux.R
import com.termux.app.domain.customization.component.ResolvedPartStyle
import com.termux.app.ui.ShellHostCallbacks
import com.termux.app.ui.partBackground

/**
 * Page 3 of the pager (the old field above the keys): an [EditText] that writes a whole line to the
 * current session on send, with a back arrow that returns to the first key grid. Inflated from the
 * same layout as before so [com.termux.app.TermuxTerminalViewClient] can still find it by id. Focus
 * and the IME are driven by the bar when the pager settles here, not by the factory, which would
 * grab focus at bar creation while every page is composed.
 */
@Composable
internal fun TextInputPage(
    pendingText: Ref<String?>,
    editTextRef: Ref<EditText?>,
    callbacks: ShellHostCallbacks,
    onBack: () -> Unit,
    backLabel: String,
    style: ResolvedPartStyle? = null,
    onDraftTextChanged: (String) -> Unit = {},
) {
    Row(modifier = Modifier.fillMaxSize()) {
        KeysBarIcon(
            label = backLabel,
            icon = QuickActionIcons.ArrowBack,
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .padding(start = 4.dp),
        )

        // Always keep one WritingField and one wrapper call site: toggling the writing-field style
        // must not recompose into a different group and recreate the AndroidView (which would drop
        // the draft and let the old onRelease clear editTextRef). The page height supplies the
        // writing-field size height, so the field only fills the remaining space.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .then(
                    if (style != null) {
                        Modifier
                            .partBackground(style)
                            .padding(horizontal = 8.dp)
                    } else {
                        Modifier
                    },
                ),
        ) {
            WritingField(
                pendingText = pendingText,
                editTextRef = editTextRef,
                callbacks = callbacks,
                style = style,
                onDraftTextChanged = onDraftTextChanged,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * The text-send field. Keeps the inflated layout id and editor-action contract intact; when
 * [style] is set the text colour becomes the resolved content colour and the stock background is
 * replaced with a transparent one so the styled wrapper supplies the fill.
 */
@Composable
private fun WritingField(
    pendingText: Ref<String?>,
    editTextRef: Ref<EditText?>,
    callbacks: ShellHostCallbacks,
    style: ResolvedPartStyle?,
    onDraftTextChanged: (String) -> Unit,
    modifier: Modifier,
) {
    val defaults = remember { Ref<Pair<Drawable?, Int>>(null) }
    val currentOnDraftTextChanged by rememberUpdatedState(onDraftTextChanged)
    AndroidView(
        factory = { context ->
            val editText = LayoutInflater.from(context)
                .inflate(R.layout.view_terminal_toolbar_text_input, null) as EditText
            defaults.value = editText.background to editText.currentTextColor
            editText.hint = context.getString(R.string.extra_keys_text_input_hint)
            editText.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    currentOnDraftTextChanged(s?.toString().orEmpty())
                }
            })
            pendingText.value?.takeIf { it.isNotEmpty() }?.let {
                editText.setText(it)
                editText.setSelection(editText.text.length)
            }
            pendingText.value = null
            editText.setOnEditorActionListener { v, _, _ ->
                callbacks.onExtraKeysTextSend(v.text.toString())
                v.setText("")
                currentOnDraftTextChanged("")
                true
            }
            editTextRef.value = editText
            applyWritingFieldStyle(editText, style)
            editText
        },
        update = { editText ->
            if (style != null) {
                applyWritingFieldStyle(editText, style)
            } else {
                defaults.value?.let { (background, textColor) ->
                    editText.background = background
                    editText.setTextColor(textColor)
                }
            }
        },
        onRelease = { editText ->
            currentOnDraftTextChanged(editText.text.toString())
            editTextRef.value = null
        },
        modifier = modifier,
    )
}

private fun applyWritingFieldStyle(editText: EditText, style: ResolvedPartStyle?) {
    if (style == null) return
    editText.setTextColor(style.content)
    editText.background = AndroidColor.TRANSPARENT.toDrawable()
}

/**
 * A clickable circled bar icon with a spoken label. A plain clickable [Icon] rather than an
 * IconButton: the 48dp touch target is explicit, while the glyph keeps its compact size.
 */
@Composable
private fun KeysBarIcon(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Simple observable holder for a value crossing a composition boundary. */
internal class Ref<T>(var value: T?)
