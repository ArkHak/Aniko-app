package com.aniko.player

/**
 * Телефон открывает плеер в компактном chrome (P13-дизайн). На Android TV компактного
 * сенсорного режима нет: видео сразу занимает экран, а контролы вызываются с пульта.
 */
actual fun playerOpensFullscreen(): Boolean = isAndroidTv()
