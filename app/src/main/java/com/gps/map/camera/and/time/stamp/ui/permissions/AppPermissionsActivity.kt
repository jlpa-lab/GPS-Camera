package com.gps.map.camera.and.time.stamp.ui.permissions

import android.Manifest
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.gps.map.camera.and.time.stamp.R
import com.gps.map.camera.and.time.stamp.app.ResumeAdsEntryRule
import com.gps.map.camera.and.time.stamp.databinding.ActivityAppPermissionsBinding
import com.gps.map.camera.and.time.stamp.ui.BaseActivity
import com.gps.map.camera.and.time.stamp.utils.Routes

class AppPermissionsActivity : BaseActivity<ActivityAppPermissionsBinding>() {

    companion object {
        const val EXTRA_FROM_ONBOARDING = "extra_from_onboarding"
    }

    private enum class PermissionKind(
        val rowId: Int,
        val titleRes: Int,
        val descriptionRes: Int,
        val iconRes: Int,
        val permissions: () -> Array<String>
    ) {
        CAMERA(
            R.id.permission_camera,
            R.string.permissions_camera_title,
            R.string.permissions_camera_description,
            R.drawable.permissions_camera,
            { arrayOf(Manifest.permission.CAMERA) }
        ),
        LOCATION(
            R.id.permission_location,
            R.string.permissions_location_title,
            R.string.permissions_location_description,
            R.drawable.permissions_location,
            {
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            }
        ),
        PHOTOS(
            R.id.permission_photos,
            R.string.permissions_photos_title,
            R.string.permissions_photos_description,
            R.drawable.permissions_photos,
            {
                arrayOf(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Manifest.permission.READ_MEDIA_IMAGES
                    } else {
                        Manifest.permission.READ_EXTERNAL_STORAGE
                    }
                )
            }
        ),
        MICROPHONE(
            R.id.permission_microphone,
            R.string.permissions_microphone_title,
            R.string.permissions_microphone_description,
            R.drawable.permissions_microphone,
            { arrayOf(Manifest.permission.RECORD_AUDIO) }
        )
    }

    private val fromOnboarding: Boolean
        get() = intent.getBooleanExtra(EXTRA_FROM_ONBOARDING, false)

    private var syncingPermissionSwitches = false
    private var requestedPermissionKind: PermissionKind? = null
    private var permissionDialog: Dialog? = null
    private var openedApplicationSettings = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val requestedKind = requestedPermissionKind
        requestedPermissionKind = null
        refreshPermissionRows()
        if (requestedKind != null && !isPermissionGranted(requestedKind)) {
            // Android can close the system prompt without granting anything
            // (including when the user taps Deny). Keep the user in our
            // permission flow and offer a clear next action instead of
            // silently sending them to Settings.
            showPermissionFollowUpDialog(requestedKind)
        } else if (fromOnboarding && allPermissionsGranted()) {
            finishPermissionFlow()
        } else if (!fromOnboarding && allPermissionsGranted()) {
            finish()
        }
    }

    override fun getLayoutActivity(): Int = R.layout.activity_app_permissions

    override fun initViews() {
        if (fromOnboarding && allPermissionsGranted()) {
            finishPermissionFlow()
            return
        }

        if (!fromOnboarding) {
            findViewById<View>(R.id.permissions_header).visibility = View.VISIBLE
            findViewById<View>(R.id.permissions_back).setOnClickListener { finish() }
        }

        PermissionKind.entries.forEach { kind ->
            val rowRoot = findViewById<View>(kind.rowId)
            rowRoot.findViewById<ImageView>(R.id.permission_icon).setImageResource(kind.iconRes)
            rowRoot.findViewById<TextView>(R.id.permission_name).setText(kind.titleRes)
            rowRoot.findViewById<TextView>(R.id.permission_description).setText(kind.descriptionRes)
            rowRoot.findViewById<View>(R.id.permission_card).setOnClickListener { onPermissionSelected(kind) }
            rowRoot.findViewById<SwitchCompat>(R.id.permission_switch).setOnCheckedChangeListener { button, checked ->
                if (syncingPermissionSwitches) return@setOnCheckedChangeListener

                if (checked) {
                    onPermissionSelected(kind)
                } else {
                    // Runtime permissions cannot be revoked by the app. Restore the
                    // switch immediately and provide the platform settings path.
                    syncingPermissionSwitches = true
                    button.isChecked = isPermissionGranted(kind)
                    syncingPermissionSwitches = false
                    if (isPermissionGranted(kind)) showPermissionSettingsDialog(kind)
                }
            }
        }

        mBinding.permissionsStart.setOnClickListener {
            if (allPermissionsGranted()) finishPermissionFlow()
        }
        mBinding.permissionsSettingsHint.setOnClickListener {
            Routes.startMainActivity(this)
            finish()
        }
        refreshPermissionRows()
    }

    override fun onResume() {
        super.onResume()
        if (::mBinding.isInitialized) refreshPermissionRows()
        if (openedApplicationSettings) {
            openedApplicationSettings = false
            // Clear the one-shot token if Android kept the app process alive
            // while the user returned with a gesture or system back.
            ResumeAdsEntryRule.consumeResumeSuppression()
        }
    }

    override fun onDestroy() {
        permissionDialog?.dismiss()
        permissionDialog = null
        super.onDestroy()
    }

    override fun onActivityBackPressed() {
        if (!fromOnboarding) finish()
    }

    private fun onPermissionSelected(kind: PermissionKind) {
        if (isPermissionGranted(kind)) {
            // Android does not allow an app to revoke its own runtime permission.
            refreshPermissionRows()
            showPermissionSettingsDialog(kind)
            return
        }

        requestPermission(kind)
    }

    private fun requestPermission(kind: PermissionKind) {
        val missing = kind.permissions().filterNot(::hasPermission)
        if (missing.isEmpty()) {
            refreshPermissionRows()
            return
        }

        requestedPermissionKind = kind
        permissionLauncher.launch(missing.toTypedArray())
    }

    private fun refreshPermissionRows() {
        syncingPermissionSwitches = true
        try {
            PermissionKind.entries.forEach { kind ->
                findViewById<View>(kind.rowId)
                    .findViewById<SwitchCompat>(R.id.permission_switch)
                    .isChecked = isPermissionGranted(kind)
            }
        } finally {
            syncingPermissionSwitches = false
        }
        val ready = allPermissionsGranted()
        mBinding.permissionsStart.isEnabled = ready
        mBinding.permissionsStart.alpha = if (ready) 1f else 0.92f
    }

    private fun allPermissionsGranted(): Boolean =
        PermissionKind.entries.all(::isPermissionGranted)

    private fun isPermissionGranted(kind: PermissionKind): Boolean {
        val permissions = kind.permissions()
        return if (kind == PermissionKind.LOCATION) {
            permissions.any(::hasPermission)
        } else {
            permissions.all(::hasPermission)
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun showPermissionFollowUpDialog(kind: PermissionKind) {
        val missing = kind.permissions().filterNot(::hasPermission)
        val canRequestAgain = missing.any {
            ActivityCompat.shouldShowRequestPermissionRationale(this, it)
        }

        if (canRequestAgain) {
            showPermissionDialog(
                kind = kind,
                title = getString(R.string.permissions_retry_title, getString(kind.titleRes)),
                message = getString(
                    R.string.permissions_retry_message,
                    getString(kind.titleRes)
                ),
                primaryText = getString(R.string.try_again),
                secondaryText = getString(R.string.permissions_not_now),
                onPrimary = { requestPermission(kind) },
                onSecondary = {}
            )
        } else {
            showPermissionSettingsDialog(kind)
        }
    }

    private fun showPermissionSettingsDialog(kind: PermissionKind) {
        showPermissionDialog(
            kind = kind,
            title = getString(R.string.permissions_settings_title, getString(kind.titleRes)),
            message = getString(
                R.string.permissions_settings_message,
                getString(kind.titleRes)
            ),
            primaryText = getString(R.string.open_settings),
            secondaryText = getString(R.string.permissions_not_now),
            onPrimary = { openApplicationSettings() },
            onSecondary = {}
        )
    }

    private fun showPermissionDialog(
        kind: PermissionKind,
        title: String,
        message: String,
        primaryText: String,
        secondaryText: String,
        onPrimary: () -> Unit,
        onSecondary: () -> Unit
    ) {
        permissionDialog?.dismiss()

        val dialog = Dialog(this)
        permissionDialog = dialog
        dialog.setContentView(R.layout.dialog_app_permission)
        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnKeyListener { _, keyCode, event ->
            keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP
        }

        dialog.findViewById<ImageView>(R.id.permission_dialog_icon)
            .setImageResource(kind.iconRes)
        dialog.findViewById<TextView>(R.id.permission_dialog_title).text = title
        dialog.findViewById<TextView>(R.id.permission_dialog_message).text = message
        dialog.findViewById<TextView>(R.id.permission_dialog_primary).apply {
            text = primaryText
            setOnClickListener {
                dialog.dismiss()
                if (permissionDialog === dialog) permissionDialog = null
                onPrimary()
            }
        }
        dialog.findViewById<TextView>(R.id.permission_dialog_secondary).apply {
            text = secondaryText
            setOnClickListener {
                dialog.dismiss()
                if (permissionDialog === dialog) permissionDialog = null
                onSecondary()
            }
        }

        dialog.setOnDismissListener {
            if (permissionDialog === dialog) permissionDialog = null
        }
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply { dimAmount = 0.52f }
            setLayout(
                (resources.displayMetrics.widthPixels * 0.88f).toInt(),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private fun openApplicationSettings() {
        // Returning from Android's app-settings page must reveal this
        // permission screen directly, without the app-level Welcome Back flow.
        openedApplicationSettings = true
        ResumeAdsEntryRule.suppressNextResume()
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            )
        )
    }

    private fun finishPermissionFlow() {
        if (fromOnboarding) {
            appSharedPref.firstOnBoarding = false
            Routes.startMainActivity(this)
        }
        finish()
    }

}
