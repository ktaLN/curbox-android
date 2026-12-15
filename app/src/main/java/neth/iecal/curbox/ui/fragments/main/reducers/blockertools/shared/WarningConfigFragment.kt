package neth.iecal.curbox.ui.fragments.main.reducers.blockertools.shared

import neth.iecal.curbox.api.ExternalUnlockProviders
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.gson.Gson
import com.journeyapps.barcodescanner.ScanContract
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import neth.iecal.curbox.R
import neth.iecal.curbox.data.models.AppBlockerWarningScreenConfig
import neth.iecal.curbox.databinding.FragmentWarningConfigBinding
import neth.iecal.curbox.ui.views.GhostAppsTip
import neth.iecal.curbox.utils.DataStoreManager

class WarningConfigFragment : Fragment() {
    private var _binding: FragmentWarningConfigBinding? = null
    private val binding get() = _binding!!

    private var initialConfig: AppBlockerWarningScreenConfig? = null
    private var formController: WarningConfigFormController? = null
    private var qrController: WarningConfigQrController? = null
    private var nfcController: WarningConfigNfcController? = null

    private var preparedUnlockMinutes: List<Long> = emptyList()
    private var preparedUnlockResetMinutes: Long = 120L
    private var preparedUnlockSummary: TextView? = null

    private val barcodeLauncher = registerForActivityResult(ScanContract()) { result ->
        qrController?.onBarcodeResult(result.contents)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initialConfig = arguments?.getString(ARG_CONFIG)?.let { configJson ->
            Gson().fromJson(configJson, AppBlockerWarningScreenConfig::class.java)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentWarningConfigBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val formController = WarningConfigFormController(
            fragment = this,
            binding = binding,
            onEachOpenChanged = {
                qrController?.refreshKeyList()
                nfcController?.refreshKeyList()
                if (this.formController?.isOnEachOpenEnabled() == true) {
                    GhostAppsTip.showIfNeeded(this)
                }
            }
        )
        val timingDialog = WarningUnlockTimingDialog(
            fragment = this,
            isOnEachOpenEnabled = formController::isOnEachOpenEnabled
        )
        val keyListRenderer = WarningUnlockKeyListRenderer(
            fragment = this,
            isOnEachOpenEnabled = formController::isOnEachOpenEnabled
        )
        val qrController = WarningConfigQrController(
            fragment = this,
            binding = binding,
            barcodeLauncher = barcodeLauncher,
            timingDialog = timingDialog,
            keyListRenderer = keyListRenderer
        )
        val nfcController = WarningConfigNfcController(
            fragment = this,
            binding = binding,
            timingDialog = timingDialog,
            keyListRenderer = keyListRenderer
        )
        this.formController = formController
        this.qrController = qrController
        this.nfcController = nfcController

        val config = initialConfig ?: AppBlockerWarningScreenConfig()
        val isNew = arguments?.getBoolean(ARG_IS_NEW)
            ?: (arguments?.getString(ARG_CONFIG) == null)
        val supportsOnEachOpen =
            arguments?.getBoolean(ARG_SUPPORTS_ON_EACH_OPEN) == true

        formController.bind(config, isNew, supportsOnEachOpen)
        preparedUnlockMinutes = config.unlockOptionMinutes
        preparedUnlockResetMinutes = config.unlockOptionResetMinutes
        if (supportsOnEachOpen) {
            addPreparedUnlockSection()
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val groups = DataStoreManager(requireContext()).settings.first().manualFocusGroups
            formController.bindFocusGroups(groups)
            val conditions = DataStoreManager(requireContext()).settings.first().externalUnlockConditions
                .filter { ExternalUnlockProviders.isAvailable(requireContext(), it) }
            formController.bindExternalConditions(conditions)
        }
        qrController.bind(config.qrKeys)
        nfcController.bind(config.nfcKeys)
        formController.setupListeners(::saveConfig)
        qrController.setupListeners()
        nfcController.setupListeners()
    }

    /**
     * Adds the ready made unlocks to the form. Only app groups use them, so the reel blocker's
     * warning screen never shows this. Built here instead of the layout so the whole feature stays
     * in one place.
     */
    private fun addPreparedUnlockSection() {
        val context = requireContext()
        val section = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(24), 0, 0)
        }
        val title = TextView(context).apply {
            text = context.getString(R.string.prepared_unlocks_title)
            textSize = 16f
        }
        val summary = TextView(context).apply {
            textSize = 14f
            setPadding(0, dp(8), 0, dp(8))
        }
        preparedUnlockSummary = summary
        val button = MaterialButton(
            context,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            setText(R.string.prepared_unlocks_configure)
            setOnClickListener { openPreparedUnlockDialog() }
        }
        section.addView(title)
        section.addView(summary)
        section.addView(button)
        binding.mainContentContainer.addView(section)
        updatePreparedUnlockSummary()
    }

    private fun openPreparedUnlockDialog() {
        PreparedUnlockOptionsDialog(this).show(
            preparedUnlockMinutes,
            preparedUnlockResetMinutes
        ) { minutes, resetMinutes ->
            preparedUnlockMinutes = minutes
            preparedUnlockResetMinutes = resetMinutes
            updatePreparedUnlockSummary()
        }
    }

    private fun updatePreparedUnlockSummary() {
        val summary = preparedUnlockSummary ?: return
        summary.text = if (preparedUnlockMinutes.isEmpty()) {
            getString(R.string.prepared_unlocks_summary_off)
        } else {
            val lengths = preparedUnlockMinutes.joinToString(", ") {
                "$it ${getString(R.string.unit_minutes)}"
            }
            getString(
                R.string.prepared_unlocks_summary,
                lengths,
                preparedUnlockResetMinutes.toString()
            )
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun saveConfig() {
        val formController = formController ?: return
        if (!formController.validate()) return
        val qrController = qrController ?: return
        val nfcController = nfcController ?: return
        val config = formController.createConfig(
            qrKeys = qrController.keys(),
            nfcKeys = nfcController.keys(),
            preparedUnlockMinutes = preparedUnlockMinutes,
            preparedUnlockResetMinutes = preparedUnlockResetMinutes
        )
        val requestKey = arguments?.getString(ARG_REQUEST_KEY) ?: RESULT_KEY
        parentFragmentManager.setFragmentResult(
            requestKey,
            Bundle().apply {
                putString(RESULT_CONFIG, Gson().toJson(config))
            }
        )
        parentFragmentManager.popBackStack()
    }

    override fun onPause() {
        super.onPause()
        nfcController?.stopTap()
    }

    override fun onDestroyView() {
        nfcController?.stopTap()
        formController = null
        qrController = null
        nfcController = null
        preparedUnlockSummary = null
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val FRAGMENT_ID = "warning_config_fragment"
        const val ARG_CONFIG = "arg_config"
        const val ARG_REQUEST_KEY = "arg_request_key"
        const val ARG_IS_NEW = "arg_is_new"
        const val ARG_SUPPORTS_ON_EACH_OPEN = "arg_supports_on_each_open"
        const val RESULT_KEY = "request_key_warning_config"
        const val RESULT_CONFIG = "result_config"

        fun newInstance(
            config: AppBlockerWarningScreenConfig,
            requestKey: String = RESULT_KEY,
            isNew: Boolean = false,
            supportsOnEachOpen: Boolean = false
        ): WarningConfigFragment {
            return WarningConfigFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_CONFIG, Gson().toJson(config))
                    putString(ARG_REQUEST_KEY, requestKey)
                    putBoolean(ARG_IS_NEW, isNew)
                    putBoolean(ARG_SUPPORTS_ON_EACH_OPEN, supportsOnEachOpen)
                }
            }
        }
    }
}
