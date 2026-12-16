package com.drift.stream.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade

val LocalPosterImageLoader = staticCompositionLocalOf<ImageLoader?> { null }

@Composable
internal fun resolvePosterImageLoader(imageLoader: ImageLoader? = null): ImageLoader {
    val platformContext = LocalPlatformContext.current
    return imageLoader
        ?: LocalPosterImageLoader.current
        ?: SingletonImageLoader.get(platformContext)
}

@Composable
fun PosterImage(
    url: String?,
    name: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = name,
    imageLoader: ImageLoader? = null,
) {
    val platformContext = LocalPlatformContext.current
    val resolvedLoader = resolvePosterImageLoader(imageLoader)
    val trimmedUrl = url?.trim()?.takeIf { it.isNotEmpty() }

    if (trimmedUrl == null) {
        PosterLetterTile(name = name, modifier = modifier)
        return
    }

    var painterState by remember(trimmedUrl, resolvedLoader) {
        mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
    }
    val isSuccess = painterState is AsyncImagePainter.State.Success
    val isError = painterState is AsyncImagePainter.State.Error

    if (isError) {
        PosterLetterTile(name = name, modifier = modifier)
        return
    }

    val request =
        remember(trimmedUrl, platformContext) {
            ImageRequest
                .Builder(platformContext)
                .data(trimmedUrl)
                .crossfade(true)
                .build()
        }

    Box(
        modifier = modifier.clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = request,
            contentDescription = if (isSuccess) contentDescription else null,
            imageLoader = resolvedLoader,
            contentScale = ContentScale.Crop,
            onState = { painterState = it },
            modifier =
                if (isSuccess) {
                    Modifier.fillMaxSize().semantics { role = Role.Image }
                } else {
                    Modifier.fillMaxSize()
                },
        )
        if (!isSuccess) {
            PosterLetterTile(name = name, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun PosterLetterTile(
    name: String,
    modifier: Modifier = Modifier,
) {
    val initial =
        name
            .trim()
            .firstOrNull()
            ?.uppercaseChar()
            ?.toString()
            .orEmpty()
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
