package neth.iecal.curbox.ui.fragments.main.reducers.blockertools.shared

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import neth.iecal.curbox.R
import neth.iecal.curbox.data.models.MAX_PICKED_UNLOCK_MINUTES

/**
 * Edits the unlock lengths the warning screen can offer ready made: up to [MAX_OPTIONS] lengths,
 * each one spent by using it and ready again after the reset. An empty slot turns that option off.
 */
internal class PreparedUnlockOptionsDialog(private val fragment: Fragment) {

    fun show(
        currentMinutes: List<Long>,
        currentResetMinutes: Long,
        onConfigured: (List<Long>, Long) -> Unit
    ) {
        val context = fragment.requireContext()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 24)
        }

        val durationInputs = (0 until MAX_OPTIONS).map { slot ->
            val input = TextInputEditText(context).apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                imeOptions = EditorInfo.IME_ACTION_NEXT
                setSelectAllOnFocus(true)
                setText(currentMinutes.getOrNull(slot)?.toString().orEmpty())
            }
            val inputLayout = TextInputLayout(
                context,
                null,
                com.google.android.material.R.attr.textInputOutlinedStyle
            ).apply {
                hint = fragment.getString(R.string.prepared_unlocks_slot, slot + 1)
                suffixText = fragment.getString(R.string.unit_minutes)
                addView(input)
            }
            input.doAfterTextChanged { inputLayout.error = null }
            container.addView(inputLayout)
            input to inputLayout
        }

        val resetInput = TextInputEditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            imeOptions = EditorInfo.IME_ACTION_DONE
            setSelectAllOnFocus(true)
            setText(currentResetMinutes.toString())
        }
        val resetLayout = TextInputLayout(
            context,
            null,
            com.google.android.material.R.attr.textInputOutlinedStyle
        ).apply {
            hint = fragment.getString(R.string.prepared_unlocks_reset)
            suffixText = fragment.getString(R.string.unit_minutes)
            addView(resetInput)
        }
        resetInput.doAfterTextChanged { resetLayout.error = null }
        container.addView(resetLayout)

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.prepared_unlocks_title)
            .setMessage(R.string.prepared_unlocks_dialog_message)
            .setView(container)
            .setPositiveButton(R.string.common_continue, null)
            .setNegativeButton(R.string.cancel, null)
            .show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val minutes = mutableListOf<Long>()
            var hasError = false
            durationInputs.forEach { (input, inputLayout) ->
                val text = input.text?.toString()?.trim().orEmpty()
                if (text.isEmpty()) return@forEach
                val value = text.toLongOrNull()
                if (value == null || value < 1L || value > MAX_PICKED_UNLOCK_MINUTES.toLong()) {
                    inputLayout.error = fragment.getString(R.string.warning_numeric_value_minimum, 1)
                    hasError = true
                    return@forEach
                }
                minutes.add(value)
            }
            val resetMinutes = resetInput.text?.toString()?.trim()?.toLongOrNull()
            if (resetMinutes == null || resetMinutes < 1L) {
                resetLayout.error = fragment.getString(R.string.warning_numeric_value_minimum, 1)
                return@setOnClickListener
            }
            if (hasError) return@setOnClickListener
            dialog.dismiss()
            onConfigured(minutes, resetMinutes)
        }
    }

    private companion object {
        const val MAX_OPTIONS = 3
    }
}