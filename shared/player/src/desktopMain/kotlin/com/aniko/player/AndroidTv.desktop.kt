package com.aniko.player

/** Desktop не участвует в Android TV форм-факторе даже при большом окне. */
actual fun isAndroidTv(): Boolean = false
