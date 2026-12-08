# PlaybackProgress

Готовый самостоятельный компонент со всеми импортами:
[PlaybackProgress.kt](app/src/main/java/ru/bezkupyur/app/ui/PlaybackProgress.kt).
Для переноса скопируйте файл и при необходимости измените `package`.
Нужны Compose Foundation, Material 3 и `lifecycle-runtime-compose`
(в проекте уже подключены). Компонент вызывается внутри `MaterialTheme`.

## Минимальный пример

```kotlin
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import ru.bezkupyur.app.ui.PlaybackProgress
import ru.bezkupyur.app.ui.PlaybackState

@Composable
fun PlaybackProgressExample() {
    var progress by remember { mutableFloatStateOf(0.35f) }

    MaterialTheme {
        PlaybackProgress(
            progress = progress,
            durationMs = 180_000L,
            playbackState = PlaybackState.Playing,
            onSeek = { progress = it },
        )
    }
}
```

Пример хранит выбранную позицию; для автоматического продвижения передавайте
актуальную позицию плеера. Если `durationMs > 0`, доля вычисляется как
`(positionMs.toDouble() / durationMs).toFloat().coerceIn(0f, 1f)`, иначе — `0f`.
В `onSeek` обновите состояние и вызовите перемотку плеера на
`(fraction.toDouble() * durationMs).toLong().coerceIn(0L, durationMs)`.
Этот перевод применяйте только при положительной длительности.

## Контракт и поведение

- `progress` и аргумент `onSeek` — доля `0f..1f`, не миллисекунды.
  Входные значения ограничиваются диапазоном; NaN и бесконечность дают `0f`.
- `durationMs <= 0` отключает перемотку. Пауза и буферизация её разрешают.
- Нажатие вызывает `onSeek` после отпускания, а перетаскивание обновляет только
  локальный предпросмотр до завершения жеста и отправляет одну итоговую позицию.
  Отмена не вызывает перемотку; `onScrubPreview` получает текущую долю во время
  движения и `null` после отпускания или отмены. Вызывающий код должен обновлять
  переданный `progress` после `onSeek`.
- Выбор привязан к первому пальцу: второе касание, смена трека или длительности
  отменяют жест. Выход за края ограничивает предпросмотр значениями `0f` и `1f`.
  Фоновые обновления позиции и смена состояния Playing/Paused/Buffering не
  сбрасывают активный выбор. Сам жест не меняет состояние воспроизведения.
- `Playing` анимирует три волны. `Paused` и `Buffering` останавливают фазу
  и плавно убирают амплитуду; удержание таймлайна делает то же самое до завершения
  выбора. Анимация учитывает lifecycle и системный масштаб.
- Компонент занимает доступную ширину и минимум 48 dp высоты, поддерживает RTL
  и стандартную доступность Material Slider. Цвета берутся из `MaterialTheme`.

Компонент подключён к полноэкранному плееру в AppScreen.kt: позиция и длительность поступают из плеера, onSeek вызывает реальную перемотку; смена трека сбрасывает состояние жеста. Проверки рендера и перемотки
находятся в `app/src/androidTest/java/ru/bezkupyur/app/Playback*Test.kt`;
их запуск выполняет GitHub Actions `Verify Android`.
