package com.aniko.player

import android.content.res.Configuration
import android.content.res.Resources

/** Телевизионный UI mode выставляет система Android TV/Google TV, а не производитель панели. */
actual fun isAndroidTv(): Boolean =
    Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_TYPE_MASK ==
        Configuration.UI_MODE_TYPE_TELEVISION
