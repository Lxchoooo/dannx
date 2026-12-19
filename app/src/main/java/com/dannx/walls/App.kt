package com.dannx.walls

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.bitmapFactoryMaxParallelism
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.dannx.walls.data.CrashReports
import com.dannx.walls.data.LastCrashStore
import com.dannx.walls.data.WallsApi
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath

class App : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        installCrashCapture()
    }

    /**
     * Guarda solo el último cierre inesperado, en el almacenamiento privado.
     * El informe no se envía a ningún lado: se ve y se comparte a mano desde
     * Ajustes. El manejador anterior sigue a cargo del cierre del proceso.
     */
    private fun installCrashCapture() {
        val store = LastCrashStore.create(applicationContext)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                store.save(
                    CrashReports.build(
                        threadName = thread.name,
                        error = error,
                        versionName = BuildConfig.VERSION_NAME,
                        versionCode = BuildConfig.VERSION_CODE,
                        sdkInt = Build.VERSION.SDK_INT,
                        deviceModel = Build.MODEL,
                        timestampMillis = System.currentTimeMillis(),
                    ),
                )
            }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                Process.killProcess(Process.myPid())
                exitProcess(1)
            }
        }
    }
    override fun newImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .crossfade(false)
            .bitmapFactoryMaxParallelism(2)
            // El caché de memoria por defecto es un cuarto de la memoria de la
            // app; con muchas miniaturas en una tablet conviene dejar aire.
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            // Coil calcula el caché de disco como un porcentaje del espacio
            // libre, que en equipos con mucho almacenamiento crece sin límite.
            // Un tope fijo mantiene el uso predecible y sigue entrando en la
            // pantalla de caché de Ajustes.
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(256L * 1024 * 1024)
                    .build()
            }
            // Comparte solo la pool de conexiones con la API: las descargas de
            // imágenes reutilizan el TLS ya abierto sin competir por el mismo
            // dispatcher que las llamadas de datos. Los tiempos se repiten
            // porque un builder nuevo no hereda los del cliente base.
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = {
                            OkHttpClient.Builder()
                                .connectionPool(WallsApi.defaultClient().connectionPool)
                                .connectTimeout(15, TimeUnit.SECONDS)
                                .readTimeout(45, TimeUnit.SECONDS)
                                .retryOnConnectionFailure(true)
                                .build()
                        },
                    ),
                )
            }
            .build()
    }
}
