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

    private val _launchPrompt = MutableStateFlow<ReleaseInfo?>(null)
    val launchPrompt: StateFlow<ReleaseInfo?> = _launchPrompt.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var downloadingRelease: ReleaseInfo? = null

    /**
     * Consulta manual. La persona ve el estado de carga y el resultado.
     * Con [force] se ignora la caché diaria; sin él se reutiliza la última
     * consulta guardada.
     */
    fun check(currentVersion: String, currentCode: Int, force: Boolean = false) {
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
                _state.value = UpdateState.Error(error.messageForUser())
            }
        }
    }

    /**
     * Consulta silenciosa al abrir Ajustes. Respeta la caché diaria y solo
     * muestra el diálogo si hay una versión más nueva; los errores de red no
     * interrumpen a la persona.
     */
    fun checkInBackground(currentVersion: String, currentCode: Int) {
        if (checkJob?.isActive == true) return
        checkJob = viewModelScope.launch {
            try {
                val release = resolveRelease(force = false)
                // Descartar no debía valer solo hasta reiniciar: la caché del
                // día seguía anunciando la misma versión al abrir la app.
                if (release.version == checkStore.dismissedVersion()) return@launch
                val latest = AppVersion.parse(release.version) ?: return@launch
                val current = AppVersion.parse(currentVersion) ?: return@launch
                if (isUpdateAvailable(latest, release.versionCode, current, currentCode)) {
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
     * Aviso al abrir la app. Es silencioso y respeta el interruptor de Ajustes:
     * solo llena el cartel del Inicio, sin abrir el diálogo de la pantalla de
     * Ajustes ni interrumpir una consulta manual que ya esté en curso.
     */
    fun checkOnLaunch(currentVersion: String, currentCode: Int) {
        if (!_launchPromptEnabled.value || checkJob?.isActive == true) return
        checkJob = viewModelScope.launch {
            try {
                val release = resolveRelease(force = false)
                if (release.version == checkStore.dismissedVersion()) return@launch
                val postponedVersion = checkStore.postponedVersion()
                val postponedUntil = checkStore.postponedUntilMs()
                if (release.version == postponedVersion && now() < postponedUntil) return@launch
                val latest = AppVersion.parse(release.version) ?: return@launch
                val current = AppVersion.parse(currentVersion) ?: return@launch
                if (isUpdateAvailable(latest, release.versionCode, current, currentCode)) {
                    _launchPrompt.value = release
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // El aviso de arranque nunca interrumpe a la persona.
            }
        }
    }

    fun setLaunchPromptEnabled(enabled: Boolean) {
        checkStore.setLaunchPromptEnabled(enabled)
        _launchPromptEnabled.value = enabled
        if (!enabled) _launchPrompt.value = null
    }

    /** Oculta el cartel hasta dentro de 3 días para esta versión. */
    fun postponeLaunchPrompt() {
        val release = _launchPrompt.value
        if (release != null) {
            checkStore.postponeLaunchUntil(now() + POSTPONE_MS, release.version)
        }
        _launchPrompt.value = null
    }

    /** Cierra el cartel sin marcar la versión como descartada. */
    fun hideLaunchPrompt() {
        _launchPrompt.value = null
    }

    /** El cartel usa la misma descarga verificada y el mismo progreso que Ajustes. */
    fun downloadFromPrompt(release: ReleaseInfo) {
        _launchPrompt.value = null
        _state.value = UpdateState.Available(release)
        download()
    }

    private suspend fun resolveRelease(force: Boolean): ReleaseInfo {
        val cached = if (force) null else checkStore.read()
        if (cached != null && now() - cached.checkedAt < DAY_MS) {
            return cached.release
        }
        val release = repository.latestRelease()
        checkStore.write(release, now())
        return release
    }

    fun download() {
        val available = _state.value as? UpdateState.Available ?: return
        downloadJob?.cancel()
        downloadingRelease = available.release
        downloadJob = viewModelScope.launch {
            _state.value = UpdateState.Downloading(0)
            try {
                val file = repository.downloadVerified(available.release) { downloaded, total ->
                    val progress = if (total > 0) {
                        ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                    } else {
                        0
                    }
                    _state.value = UpdateState.Downloading(progress)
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
        val version = when (current) {
            is UpdateState.Available -> current.release.version
            is UpdateState.Ready -> current.release.version
            is UpdateState.Permission -> current.release.version
            is UpdateState.Error -> current.release?.version
            else -> null
        }
        if (version != null) checkStore.markDismissed(version)
        checkJob?.cancel()
        downloadJob?.cancel()
        downloadingRelease = null
        _launchPrompt.value = null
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
        private const val POSTPONE_MS = 3L * 24L * 60L * 60L * 1000L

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
