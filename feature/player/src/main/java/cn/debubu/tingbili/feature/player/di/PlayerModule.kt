package cn.debubu.tingbili.feature.player.di

import android.content.Context
import android.content.pm.ApplicationInfo
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** 字幕管线 IO 调度器：万行字幕 JSON 编解码 + Room 读写不在主线程；单测直传 TestDispatcher。 */
@Module
@InstallIn(SingletonComponent::class)
object PlayerModule {

    @Provides
    @Singleton
    @Named("subtitleIo")
    fun provideSubtitleIo(): CoroutineDispatcher = Dispatchers.IO

    /**
     * 是否 debuggable 包（debug=true；perfDebug/release=false）。
     * 与 DatabaseModule 同口径走 ApplicationInfo.FLAG_DEBUGGABLE，不用 library 模块不可靠的 BuildConfig.DEBUG。
     * 供播放页位置回拨诊断 Snackbar 门控用（只在 debug 包生效）。
     */
    @Provides
    @Singleton
    @Named("debuggable")
    fun provideDebuggable(@ApplicationContext context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
}
