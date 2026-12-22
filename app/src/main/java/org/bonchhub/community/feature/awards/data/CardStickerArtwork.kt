package org.bonchhub.community.feature.awards.data

import android.graphics.Canvas
import android.util.Log
import android.util.LruCache
import androidx.core.graphics.createBitmap
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.LottieDrawable
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.coroutines.DefaultDispatcher
import org.bonchhub.community.feature.awards.domain.AwardSticker
import org.bonchhub.community.feature.cardmetal.domain.CardStickerDieCut
import org.bonchhub.community.feature.cardmetal.ui.CardStickerPaper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CardStickerArtwork @Inject constructor(
    private val library: AwardStickerLibrary,
    @param:ApplicationScope private val scope: CoroutineScope,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) {
    enum class Size(internal val side: Int, internal val smallest: Int) {
        CARD(side = 640, smallest = 160),

        TILE(side = 208, smallest = 208),
    }

    private val papers = object : LruCache<String, CardStickerPaper>(MAX_BYTES) {
        override fun sizeOf(key: String, value: CardStickerPaper): Int = value.byteCount
    }

    private val lock = Mutex()
    private val inFlight = HashMap<String, Deferred<CardStickerPaper?>>()

    fun cached(sticker: AwardSticker, size: Size = Size.CARD): CardStickerPaper? = papers.get(key(sticker, size))

    suspend fun paper(sticker: AwardSticker, size: Size = Size.CARD): CardStickerPaper? {
        val key = key(sticker, size)
        papers.get(key)?.let { return it }
        val job = lock.withLock {
            inFlight.getOrPut(key) {
                scope.async(dispatcher) { make(sticker, size)?.also { papers.put(key, it) } }
                    .also { deferred ->
                        deferred.invokeOnCompletion {
                            scope.launch { lock.withLock { inFlight.remove(key, deferred) } }
                        }
                    }
            }
        }
        return job.await()
    }

    private suspend fun make(sticker: AwardSticker, size: Size): CardStickerPaper? = try {
        library.composition(sticker)?.let { composition ->
            val artSide = CardStickerDieCut.artSide(size.side)
            val cut = CardStickerDieCut.cut(restingFrame(composition, artSide), artSide, size.side)
            CardStickerPaper.of(cut.pixels, size.side, cut.outline, size.smallest)
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        Log.w(TAG, "sticker ${sticker.id.take(12)} not printed: ${error.javaClass.simpleName}")
        null
    }

    private fun restingFrame(composition: LottieComposition, side: Int): IntArray {
        val drawable = LottieDrawable().apply {
            this.composition = composition
            progress = 0f
            setBounds(0, 0, side, side)
        }
        val bitmap = createBitmap(side, side)
        drawable.draw(Canvas(bitmap))
        val pixels = IntArray(side * side)
        bitmap.getPixels(pixels, 0, side, 0, 0, side, side)
        bitmap.recycle()
        return pixels
    }

    private fun key(sticker: AwardSticker, size: Size) = "${sticker.id}:${size.name}"

    private companion object {
        const val TAG = "CardStickers"

        const val MAX_BYTES = 32 * 1024 * 1024
    }
}
