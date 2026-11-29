package dev.floxy

import android.Manifest
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.FileProvider
import androidx.core.content.edit
import dev.floxy.ui.FloxyScreen
import dev.floxy.vpn.FloxyVpnService
import java.io.File

class MainActivity : ComponentActivity() {
    private val model by viewModels<FloxyViewModel>()
    private var pendingProfile: String? = null
    private var profileImported: (() -> Unit)? = null
    private val photoFile get() = File(cacheDir, "qr/scan.jpg")

    private val vpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val profile = pendingProfile
        pendingProfile = null
        if (profile != null && it.resultCode == RESULT_OK) startAfterPermission(profile)
        else model.message("Android не выдал разрешение на VPN")
    }

    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingProfile?.let { startVpn(it) }
        pendingProfile = null
    }

    private val chooseImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val onImported = profileImported
        profileImported = null
        if (uri != null) model.importQr(uri, { onImported?.invoke() })
    }

    private val chooseProfile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val onImported = profileImported
        profileImported = null
        if (uri != null) model.importFile(uri) { onImported?.invoke() }
    }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val onImported = profileImported
        profileImported = null
        val file = photoFile
        if (taken && file.isFile) model.importQr(photoUri(file), { onImported?.invoke() }, { file.delete() })
        else file.delete()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingProfile = savedInstanceState?.getString("pendingProfile")
        enableEdgeToEdge()
        setContent {
            FloxyScreen(
                model = model,
                connect = ::requestVpn,
                disconnect = { FloxyVpnService.requestDisconnect(this) },
                chooseQr = { callback ->
                    profileImported = callback
                    chooseImage.launch("image/*")
                },
                takeQr = ::takeQrPhoto,
                chooseProfile = { callback ->
                    profileImported = callback
                    chooseProfile.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                },
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pendingProfile", pendingProfile)
        super.onSaveInstanceState(outState)
    }

    private fun requestVpn(id: String) {
        pendingProfile = id
        val permission = VpnService.prepare(this)
        if (permission == null) startAfterPermission(id) else vpnPermission.launch(permission)
    }

    private fun startAfterPermission(id: String) {
        val prefs = getPreferences(MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !prefs.getBoolean("notificationsAsked", false)
        ) {
            prefs.edit { putBoolean("notificationsAsked", true) }
            pendingProfile = id
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            pendingProfile = null
            startVpn(id)
        }
    }

    private fun startVpn(id: String) {
        try {
            FloxyVpnService.requestConnect(this, id)
        } catch (_: IllegalStateException) {
            model.message("Не удалось запустить VPN из текущего состояния Android")
        }
    }

    private fun takeQrPhoto(callback: () -> Unit) {
        try {
            val file = photoFile
            file.parentFile?.mkdirs()
            file.delete()
            profileImported = callback
            takePhoto.launch(photoUri(file))
        } catch (_: Exception) {
            profileImported = null
            photoFile.delete()
            model.message("Камера недоступна. Можно выбрать изображение с QR-кодом.")
        }
    }

    private fun photoUri(file: File) = FileProvider.getUriForFile(this, "$packageName.qr", file)
}
