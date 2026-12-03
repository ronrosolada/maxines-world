package com.maxinesworld.app.di

import android.content.Context
import com.maxinesworld.corenetwork.ContentEndpoints
import com.maxinesworld.corenetwork.MediaCatalogClient
import com.maxinesworld.corenetwork.MediaDownloader
import com.maxinesworld.corenetwork.MediaLibrary
import com.maxinesworld.corenetwork.MediaStorage
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object MediaModule {
    // Optional lesson media served by the DreamNAS content host. The address is a DNS
    // name supplied through build config (see ContentEndpoints), so no LAN address
    // reaches the source tree or the packaged APK. The app's default lesson path is
    // bundled; this endpoint serves optional media only.
    private val MEDIA_BASE_URL: String = ContentEndpoints.baseUrl
    private val MEDIA_CATALOG_URL: String = "$MEDIA_BASE_URL/media/catalog.json"

    @Provides
    @Singleton
    fun provideMediaStorage(@ApplicationContext context: Context): MediaStorage {
        return MediaStorage(File(context.filesDir, "maxines-media"))
    }

    @Provides
    @Singleton
    fun provideMediaLibrary(@ApplicationContext context: Context, storage: MediaStorage): MediaLibrary {
        val client = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        return MediaLibrary(
            catalogUrl = MEDIA_CATALOG_URL,
            mediaBaseUrl = MEDIA_BASE_URL,
            catalogClient = MediaCatalogClient(client),
            downloader = MediaDownloader(client, storage),
            storage = storage,
        )
    }
}


@EntryPoint
@InstallIn(SingletonComponent::class)
interface MediaLibraryEntryPoint {
    fun mediaLibrary(): MediaLibrary
}
