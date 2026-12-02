package com.dannx.walls

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.dannx.walls.data.WallsApi
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

class App : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        val context = this
        return ImageLoader.Builder(context)
            .crossfade(false)
            .bitmapFactoryMaxParallelism(2)
            // El caché de memoria por defecto es un cuarto de la memoria de la
            // app; con muchas miniaturas en una tablet conviene dejar aire.
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.20)
                    .build()
            }
            // Coil calcula el caché de disco como un porcentaje del espacio
            // libre, que en equipos con mucho almacenamiento crece sin límite.
            // Un tope fijo mantiene el uso predecible y sigue entrando en la
            // pantalla de caché de Ajustes.
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(256L * 1024 * 1024)
                    .build()
            }
            // Comparte solo la pool de conexiones con la API: las descargas de
            // imágenes reutilizan el TLS ya abierto sin competir por el mismo
            // dispatcher que las llamadas de datos. Los tiempos se repiten
            // porque un builder nuevo no hereda los del cliente base.
            .okHttpClient {
                OkHttpClient.Builder()
                    .connectionPool(WallsApi.defaultClient().connectionPool)
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(45, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(true)
                    .build()
            }
            .build()
    }
}
