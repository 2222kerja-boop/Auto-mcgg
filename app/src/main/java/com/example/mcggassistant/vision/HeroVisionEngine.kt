package com.example.mcggassistant.vision

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class HeroTemplate(val name: String, val cost: Int, val bitmap: Bitmap)
data class HeroMatch(
    val name: String,
    val cost: Int,
    val confidence: Float,
    val centerX: Int,
    val centerY: Int,
    val slotIndex: Int,
)

fun interface TemplateMatcher {
    fun confidence(sample: Bitmap, template: Bitmap): Float
}

class SampledColorTemplateMatcher : TemplateMatcher {
    override fun confidence(sample: Bitmap, template: Bitmap): Float {
        var distanceTotal = 0.0
        val samplesPerAxis = 5
        for (row in 0 until samplesPerAxis) {
            for (column in 0 until samplesPerAxis) {
                val sampleColor = sample.getPixel(
                    ((column + 0.5f) * sample.width / samplesPerAxis).toInt().coerceIn(0, sample.width - 1),
                    ((row + 0.5f) * sample.height / samplesPerAxis).toInt().coerceIn(0, sample.height - 1),
                )
                val templateColor = template.getPixel(
                    ((column + 0.5f) * template.width / samplesPerAxis).toInt().coerceIn(0, template.width - 1),
                    ((row + 0.5f) * template.height / samplesPerAxis).toInt().coerceIn(0, template.height - 1),
                )
                val red = (Color.red(sampleColor) - Color.red(templateColor)).toDouble()
                val green = (Color.green(sampleColor) - Color.green(templateColor)).toDouble()
                val blue = (Color.blue(sampleColor) - Color.blue(templateColor)).toDouble()
                distanceTotal += kotlin.math.sqrt(red * red + green * green + blue * blue)
            }
        }
        val meanDistance = distanceTotal / (samplesPerAxis * samplesPerAxis)
        return (1f - (meanDistance / 441.7).toFloat()).coerceIn(0f, 1f)
    }
}

class HeroVisionEngine(
    private val matcher: TemplateMatcher = SampledColorTemplateMatcher(),
) {
    private var templates: List<HeroTemplate> = emptyList()

    fun loadTemplates(assets: AssetManager) {
        templates = assets.list("heroes").orEmpty().mapNotNull { filename ->
            val cost = Regex("""_([1-5])\.""").find(filename)?.groupValues?.get(1)?.toIntOrNull()
                ?: return@mapNotNull null
            val bitmap = assets.open("heroes/$filename").use { BitmapFactory.decodeStream(it) }
                ?: return@mapNotNull null
            HeroTemplate(filename.substringBeforeLast('.'), cost, bitmap)
        }
    }

    suspend fun scan(bitmap: Bitmap, cells: Int = 5, threshold: Float = 0.88f): List<HeroMatch> =
        withContext(Dispatchers.Default) {
            require(cells in 1..10)
            if (templates.isEmpty()) return@withContext emptyList()
            val cellWidth = bitmap.width / cells
            if (cellWidth == 0) return@withContext emptyList()
            (0 until cells).mapNotNull { index ->
                val left = index * cellWidth
                val width = if (index == cells - 1) bitmap.width - left else cellWidth
                val sample = Bitmap.createBitmap(bitmap, left, 0, width, bitmap.height)
                try {
                    val best = templates.maxByOrNull { matcher.confidence(sample, it.bitmap) }
                        ?: return@mapNotNull null
                    val score = matcher.confidence(sample, best.bitmap)
                    if (score < threshold) null else HeroMatch(
                        best.name,
                        best.cost,
                        score,
                        left + width / 2,
                        bitmap.height / 2,
                        index,
                    )
                } finally {
                    sample.recycle()
                }
            }
        }
}
