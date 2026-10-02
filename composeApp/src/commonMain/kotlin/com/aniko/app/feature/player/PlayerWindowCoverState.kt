package com.aniko.app.feature.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Признак «полноэкранное видео занимает всю контентную область окна приложения».
 *
 * Пишется [PlayerScreen] (общий код, запись безвредна на всех платформах), читается только
 * desktop-хромом (`AnikoDesktopChrome.kt`): нативные видео-/оверлей-окна VLCJ-плеера квадратные
 * и в fullscreen доходят до нижних углов главного окна, поэтому на время fullscreen-воспроизведения
 * скругление углов окна снимается — иначе углы видео торчали бы из-под скруглённых углов окна.
 *
 * Snapshot-state, а не StateFlow: и писатель (эффект в [PlayerScreen]), и читатель (хром окна)
 * живут на главном потоке Compose, лишняя инфраструктура потоков не нужна.
 */
internal object PlayerWindowCoverState {
    var coversWindow by mutableStateOf(false)
}
