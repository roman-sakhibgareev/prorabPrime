package ru.prorabprime.feature.objects.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import ru.prorabprime.designsystem.components.ServerImage
import ru.prorabprime.domain.model.CoverCrop
import ru.prorabprime.domain.model.ServerFilePath

internal const val COVER_ASPECT_RATIO = 1.8f

@Composable
internal fun CoverCropImage(
    path: ServerFilePath,
    crop: CoverCrop,
    modifier: Modifier = Modifier,
) {
    ServerImage(
        path = path,
        contentDescription = null,
        modifier = modifier.clipToBounds(),
        alignment = BiasAbsoluteAlignment(crop.horizontalBias, crop.verticalBias),
        contentScale = object : ContentScale {
            override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor {
                val scale = ContentScale.Crop.computeScaleFactor(srcSize, dstSize)
                return ScaleFactor(scale.scaleX * crop.zoom, scale.scaleY * crop.zoom)
            }
        },
    )
}
