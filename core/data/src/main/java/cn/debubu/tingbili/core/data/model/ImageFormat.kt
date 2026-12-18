package cn.debubu.tingbili.core.data.model

import android.os.Build

enum class ImageFormat(val suffix: String) {
    AVIF("avif"),
    WEBP("webp"),
    JPEG("jpg");

    companion object {
        fun fromKey(value: String?): ImageFormat =
            entries.firstOrNull { it.name == value } ?: default()

        /** 未设置（首次安装）时的默认格式：AVIF 系统解码 Android 12 起才有，低版本默认 WebP，免得封面全白。已存的显式值不受此影响。 */
        fun default(): ImageFormat = defaultForSdk(Build.VERSION.SDK_INT)

        fun defaultForSdk(sdkInt: Int): ImageFormat =
            if (sdkInt >= Build.VERSION_CODES.S) AVIF else WEBP
    }
}
