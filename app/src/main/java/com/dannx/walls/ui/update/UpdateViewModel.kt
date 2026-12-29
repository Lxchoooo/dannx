package com.dannx.walls.ui.update

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.security.MessageDigest
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dannx.walls.R
import com.dannx.walls.data.update.AppVersion
import com.dannx.walls.data.update.GitHubUpdateRepository
import com.dannx.walls.data.update.NoUpdateCheckStore
import com.dannx.walls.data.update.ReleaseInfo
import com.dannx.walls.data.update.UpdateCheckPrefs
import com.dannx.walls.data.update.UpdateCheckStore
import com.dannx.walls.data.update.UpdateError
import com.dannx.walls.data.update.UpdateRepository
import com.dannx.walls.data.update.isUpdateAvailable
import com.dannx.walls.update.UPDATE_POSTPONE_MS
import com.dannx.walls.util.StringResolver
import com.dannx.walls.util.get
import com.dannx.walls.util.stringResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class UpdateViewModel(
    private val repository: UpdateRepository,
    private val strings: StringResolver,
    private val checkStore: UpdateCheckStore = NoUpdateCheckStore,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _launchPromptEnabled = MutableStateFlow(checkStore.launchPromptEnabled())
    val launchPromptEnabled: StateFlow<Boolean> = _launchPromptEnabled.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(checkStore.notificationsEnabled())
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var downloadingRelease: ReleaseInfo? = null
    private var launchPromptVersion: String? = null
    private var lastLaunchCheckAt = 0L
    private var lastVersion: String? = null
    private var lastCode: Int = 0

    /**
     * Consulta manual. La persona ve el estado de carga y el resultado.
     * Con [force] se ignora la caché diaria; sin él se reutiliza la última
     * consulta guardada.
     */
    fun check(currentVersion: String, currentCode: Int, force: Boolean = false) {
        lastVersion = currentVersion
        lastCode = currentCode
        launchPromptVersion = null
        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            _state.value = UpdateState.Checking
            try {
                val release = resolveRelease(force)
                val latest = AppVersion.parse(release.version)
                    ?: throw UpdateError.Format
                val current = AppVersion.parse(currentVersion)
                    ?: throw UpdateError.Format
                if (isUpdateAvailable(latest, release.versionCode, current, currentCode)) {
                    _state.value = UpdateState.Available(release)
                } else {
                    _state.value = UpdateState.UpToDate(currentVersion)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.value = UpdateState.Error(
                    message = error.messageForUser(),
                    retry = UpdateRetry.CHECK,
                )
            }
        }
    }

    /**
     * Consulta silenciosa al abrir Ajustes. Revalida contra GitHub con una
     * ventana corta de caché y solo muestra el diálogo si hay una versión más
     * nueva; los errores de red no interrumpen a la persona.
     */
    fun checkInBackground(currentVersion: String, currentCode: Int) {
        if (checkJob?.isActive == true || _state.value !is UpdateState.Idle) return
        lastVersion = currentVersion
        lastCode = currentCode
        checkJob = viewModelScope.launch {
            try {
                val release = resolveRelease(
                    force = false,
                    maxCacheAgeMs = BACKGROUND_CACHE_MS,
                    fallbackToCache = true,
                )
                if (suppressesAutomaticPrompt(release.version)) return@launch
                val latest = AppVersion.parse(release.version) ?: return@launch
                val current = AppVersion.parse(currentVersion) ?: return@launch
                if (isUpdateAvailable(latest, release.versionCode, current, currentCode)) {
                    launchPromptVersion = null
                    _state.value = UpdateState.Available(release)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // La consulta silenciosa no muestra errores.
            }
        }
    }

    /**
     * Aviso al abrir la app. Revalida contra GitHub sin esperar a que venza
     * la caché diaria, y muestra el diálogo global de actualización esté la
     * persona en la pantalla que esté. Respeta el interruptor de Ajustes y el
     * “más tarde” de tres días.
     */
    fun checkOnLaunch(currentVersion: String, currentCode: Int) {
        if (!_launchPromptEnabled.value || checkJob?.isActive == true || _state.value !is UpdateState.Idle) {
            return
        }
        val checkStartedAt = now()
        if (lastLaunchCheckAt != 0L && checkStartedAt - lastLaunchCheckAt < LAUNCH_RECHECK_MS) {
            return
        }
        lastLaunchCheckAt = checkStartedAt
        lastVersion = currentVersion
        lastCode = currentCode
        checkJob = viewModelScope.launch {
            try {
                val release = resolveRelease(force = true, fallbackToCache = true)
                if (suppressesAutomaticPrompt(release.version)) return@launch
                val latest = AppVersion.parse(release.version) ?: return@launch
                val current = AppVersion.parse(currentVersion) ?: return@launch
                if (isUpdateAvailable(latest, release.versionCode, current, currentCode)) {
                    launchPromptVersion = release.version
                    _state.value = UpdateState.Available(release)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // El aviso de arranque nunca interrumpe a la persona.
            }
        }
    }

    private fun suppressesAutomaticPrompt(version: String): Boolean {
        if (version == checkStore.dismissedVersion()) return true
        return version == checkStore.postponedVersion() &&
            now() < checkStore.postponedUntilMs()
    }

    fun setLaunchPromptEnabled(enabled: Boolean) {
        checkStore.setLaunchPromptEnabled(enabled)
        _launchPromptEnabled.value = enabled
        val current = _state.value as? UpdateState.Available
        if (!enabled && current != null && current.release.version == launchPromptVersion) {
            launchPromptVersion = null
            checkJob?.cancel()
            _state.value = UpdateState.Idle
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        checkStore.setNotificationsEnabled(enabled)
        _notificationsEnabled.value = enabled
    }

    fun notificationPermissionAsked(): Boolean = checkStore.notificationPermissionAsked()

    fun markNotificationPermissionAsked() {
        checkStore.markNotificationPermissionAsked()
    }

    /** Reintenta la comprobación o la descarga que falló, según el error. */
    fun retry() {
        val error = _state.value as? UpdateState.Error ?: return
        when (error.retry) {
            UpdateRetry.CHECK -> {
                val version = lastVersion ?: return
                check(version, lastCode, force = true)
            }
            UpdateRetry.DOWNLOAD -> {
                val release = error.release ?: return
                _state.value = UpdateState.Available(release)
                download()
            }
            null -> Unit
        }
    }

    private suspend fun resolveRelease(
        force: Boolean,
        maxCacheAgeMs: Long = DAY_MS,
        fallbackToCache: Boolean = false,
    ): ReleaseInfo {
        val cached = checkStore.read()
        if (!force && cached != null && now() - cached.checkedAt < maxCacheAgeMs) {
            return cached.release
        }
        return try {
            repository.latestRelease().also { release ->
                checkStore.write(release, now())
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (fallbackToCache && cached != null) cached.release else throw error
        }
    }

    fun download() {
        val available = _state.value as? UpdateState.Available ?: return
        launchPromptVersion = null
        downloadJob?.cancel()
        downloadingRelease = available.release
        downloadJob = viewModelScope.launch {
            _state.value = UpdateState.Downloading(0, available.release)
            try {
                val file = repository.downloadVerified(available.release) { downloaded, total ->
                    val progress = if (total > 0) {
                        ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                    } else {
                        0
                    }
                    _state.value = UpdateState.Downloading(progress, available.release)
                }
                downloadingRelease = null
                _state.value = UpdateState.Ready(file, available.release)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                downloadingRelease = null
                _state.value = UpdateState.Error(
                    message = error.messageForUser(),
                    release = available.release,
                    retry = UpdateRetry.DOWNLOAD,
                )
            }
        }
    }

    fun cancelDownload() {
        val release = downloadingRelease ?: return
        downloadingRelease = null
        downloadJob?.cancel()
        _state.value = UpdateState.Available(release)
    }

    fun dismiss() {
        val current = _state.value
        // Un error de descarga o instalación no es un descarte: cerrar el
        // aviso no debe silenciar esa versión para siempre.
        val version = when (current) {
            is UpdateState.Available -> current.release.version
            is UpdateState.Downloading -> current.release.version
            is UpdateState.Ready -> current.release.version
            is UpdateState.Permission -> current.release.version
            else -> null
        }
        if (version != null) {
            if (current is UpdateState.Available && version == launchPromptVersion) {
                checkStore.postponeLaunchUntil(now() + UPDATE_POSTPONE_MS, version)
            } else {
                checkStore.markDismissed(version)
            }
        }
        launchPromptVersion = null
        checkJob?.cancel()
        downloadJob?.cancel()
        downloadingRelease = null
        _state.value = UpdateState.Idle
    }

    /**
     * Abre el instalador del sistema. Android exige que el usuario habilite
     * “instalar apps desconocidas” para DannX antes de aceptar el APK.
     */
    fun install(context: Context) {
        val current = _state.value
        val file = when (current) {
            is UpdateState.Ready -> current.file
            is UpdateState.Permission -> current.file
            else -> return
        }
        val release = when (current) {
            is UpdateState.Ready -> current.release
            is UpdateState.Permission -> current.release
            else -> return
        }
        val appContext = context.applicationContext
        // El APK debe traer el mismo paquete y la misma clave que la app
        // instalada: el checksum viene de la misma release y no autentica
        // al publicador.
        val packageManager = appContext.packageManager
        fun signerDigests(info: android.content.pm.PackageInfo?): Set<String> =
            info?.signingInfo?.signingCertificateHistory?.map { certificate ->
                MessageDigest.getInstance("SHA-256")
                    .digest(certificate.toCharsString().toByteArray(Charsets.UTF_8))
                    .joinToString("") { byte -> "%02x".format(byte) }
            }?.toSet().orEmpty()
        val archiveInfo = packageManager.getPackageArchiveInfo(
            file.absolutePath,
            PackageManager.GET_SIGNING_CERTIFICATES,
        )
        val installedInfo = packageManager.getPackageInfo(
            appContext.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES,
        )
        val archiveDigests = signerDigests(archiveInfo)
        if (
            archiveInfo?.packageName != appContext.packageName ||
            archiveDigests.isEmpty() ||
            archiveDigests != signerDigests(installedInfo)
        ) {
            _state.value = UpdateState.Error(
                strings.get(R.string.update_error_install),
                release,
            )
            return
        }
        if (!appContext.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.Permission(file, release)
            runCatching {
                appContext.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        "package:${appContext.packageName}".toUri(),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(intent) }
            .onFailure {
                _state.value = UpdateState.Error(
                    strings.get(R.string.update_error_install),
                    release,
                )
            }
    }

    private fun Throwable.messageForUser(): String = when (this) {
        is UpdateError.Network -> strings.get(R.string.update_error_network)
        is UpdateError.NoRelease -> strings.get(R.string.update_error_no_release)
        is UpdateError.Format -> strings.get(R.string.update_error_format)
        is UpdateError.MissingAsset -> strings.get(R.string.update_error_asset)
        is UpdateError.Checksum -> strings.get(R.string.update_error_checksum)
        is UpdateError.Download -> strings.get(R.string.update_error_download)
        else -> strings.get(R.string.update_error_download)
    }

    companion object {
        private const val APK_MIME = "application/vnd.android.package-archive"
        private const val DAY_MS = 24L * 60L * 60L * 1000L
        private const val BACKGROUND_CACHE_MS = 5L * 60L * 1000L
        private const val LAUNCH_RECHECK_MS = 60L * 1000L

        fun factory(application: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                UpdateViewModel(
                    repository = GitHubUpdateRepository(application),
                    strings = application.stringResolver(),
                    checkStore = UpdateCheckPrefs(application),
                )
            }
        }
    }
}
