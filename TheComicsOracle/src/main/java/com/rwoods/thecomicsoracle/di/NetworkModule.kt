package com.rwoods.thecomicsoracle.di

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.rwoods.thecomicsoracle.BuildConfig
import com.rwoods.thecomicsoracle.data.interceptor.CacheInterceptor
import com.rwoods.thecomicsoracle.data.service.ComicsOracleApiService
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import timber.log.Timber
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val TIMEOUT_SECONDS = 30L
    private const val HEADER_APP_CHECK = "X-Firebase-AppCheck"
    private val SENSITIVE_QUERY_PARAM_REGEX =
        Regex("([?&](?:api_key|key|token)=)([^&\\s]+)", RegexOption.IGNORE_CASE)

    @Provides
    @Singleton
    fun provideHttpLoggingInterceptor(): HttpLoggingInterceptor {
        val logger = object : HttpLoggingInterceptor.Logger {
            override fun log(message: String) {
                val redacted = SENSITIVE_QUERY_PARAM_REGEX.replace(message, "$1REDACTED")
                HttpLoggingInterceptor.Logger.DEFAULT.log(redacted)
            }
        }
        return HttpLoggingInterceptor(logger).apply {
            redactHeader(HEADER_APP_CHECK)
            redactHeader("Authorization")
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.HEADERS
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }
    }

    @Provides
    @Singleton
    fun provideHeaderInterceptor(): Interceptor {
        return Interceptor { chain ->
            val request = chain.request().newBuilder()
                .header("Accept", "application/json")
                .build()
            chain.proceed(request)
        }
    }

    @Provides
    @Singleton
    fun provideMoshi(): Moshi {
        return Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
    }

    @Provides
    @Singleton
    fun provideHttpCache(@ApplicationContext context: Context): Cache {
        val cacheSize = 10 * 1024 * 1024L
        val httpCacheDirectory = File(context.cacheDir, "http-cache")
        return Cache(httpCacheDirectory, cacheSize)
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        cache: Cache,
        headerInterceptor: Interceptor,
        loggingInterceptor: HttpLoggingInterceptor
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .cache(cache)
            .addInterceptor { chain ->
                val requestBuilder = chain.request().newBuilder()
                val appCheckToken = try {
                    Tasks.await(Firebase.appCheck.getAppCheckToken(false)).token
                } catch (e: Exception) {
                    Timber.w(e, "Failed to retrieve Firebase App Check token")
                    null
                }
                if (!appCheckToken.isNullOrBlank()) {
                    requestBuilder.header(HEADER_APP_CHECK, appCheckToken)
                }
                chain.proceed(requestBuilder.build())
            }
            .addInterceptor(headerInterceptor)
            .addInterceptor(loggingInterceptor)
            .addInterceptor(CacheInterceptor())
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(moshi: Moshi, okHttpClient: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi).asLenient())
            .build()
    }

    @Provides
    @Singleton
    fun provideComicsOracleApiService(retrofit: Retrofit): ComicsOracleApiService {
        return retrofit.create(ComicsOracleApiService::class.java)
    }
}
