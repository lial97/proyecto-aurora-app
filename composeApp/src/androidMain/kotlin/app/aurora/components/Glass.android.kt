package app.aurora.components

/** RenderEffect (necesario para desenfocar en vivo) llegó en Android 12. */
internal actual val liveBlurSupported: Boolean = android.os.Build.VERSION.SDK_INT >= 31
