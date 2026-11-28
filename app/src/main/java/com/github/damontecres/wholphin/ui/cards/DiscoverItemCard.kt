package com.github.damontecres.wholphin.ui.cards

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.AcquisitionHealth
import com.github.damontecres.wholphin.data.model.AcquisitionLifecycle
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.enableMarquee
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import kotlinx.coroutines.delay

@Composable
fun DiscoverItemCard(
    item: DiscoverItem?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    showOverlay: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    width: Dp = Cards.height2x3 * AspectRatios.TALL,
    mediaPresentation: CardMediaPresentation? = null,
    preferAcquisitionStateOverlay: Boolean = false,
    useFallbackText: Boolean = false,
    savedToWatchlist: Boolean = false,
    compactLabels: Boolean = false,
    showTitles: Boolean = true,
    showAvailableIndicator: Boolean = true,
    artworkAlpha: Float = 1f,
    artworkColorFilter: ColorFilter? = null,
    bottomBadge: String? = null,
    posterOverlay: (@Composable BoxScope.() -> Unit)? = null,
) {
    val focused by interactionSource.collectIsFocusedAsState()
    var focusedAfterDelay by remember { mutableStateOf(false) }

    val hideOverlayDelay = 500L
    if (focused) {
        LaunchedEffect(Unit) {
            delay(hideOverlayDelay)
            if (focused) {
                focusedAfterDelay = true
            } else {
                focusedAfterDelay = false
            }
        }
    } else {
        focusedAfterDelay = false
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.size(width, Dp.Unspecified),
    ) {
        Card(
            modifier =
                Modifier
                    .size(width, Dp.Unspecified)
                    .aspectRatio(AspectRatios.TALL),
            onClick = onClick,
            onLongClick = onLongClick,
            interactionSource = interactionSource,
            colors =
                CardDefaults.colors(
                    containerColor = Color.Transparent,
                ),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize(),
            ) {
                ItemCardImage(
                    imageUrl = item?.posterUrl,
                    name = item?.title,
                    showOverlay = false,
                    favorite = false,
                    watched = false,
                    unwatchedCount = 0,
                    watchedPercent = null,
                    numberOfVersions = -1,
                    mediaPresentation = mediaPresentation,
                    useFallbackText = useFallbackText,
                    contentScale = ContentScale.FillBounds,
                    artworkAlpha = artworkAlpha,
                    artworkColorFilter = artworkColorFilter,
                    modifier =
                        Modifier
                            .fillMaxSize(),
                )
                when (item?.availability) {
                    SeerrAvailability.PENDING,
                    SeerrAvailability.PROCESSING,
                    -> {
                        PendingIndicator(Modifier.align(Alignment.TopEnd))
                    }

                    SeerrAvailability.PARTIALLY_AVAILABLE -> {
                        PartiallyAvailableIndicator(Modifier.align(Alignment.TopEnd))
                    }

                    SeerrAvailability.AVAILABLE,
                    -> {
                        if (showAvailableIndicator) AvailableIndicator(Modifier.align(Alignment.TopEnd))
                    }

                    SeerrAvailability.BLOCKLISTED -> {
                        // TODO handle block listed
//                        BlocklistedIndicator(Modifier.align(Alignment.TopEnd))
                    }

                    SeerrAvailability.UNKNOWN,
                    SeerrAvailability.DELETED,
                    null,
                    -> {
                    }
                }
                if (savedToWatchlist) {
                    WatchlistIndicator(Modifier.align(Alignment.BottomEnd))
                }
                if (bottomBadge != null) {
                    Text(
                        text = bottomBadge,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 12.sp,
                        maxLines = 1,
                        modifier =
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                                .background(AppColors.TransparentBlack50, RoundedCornerShape(8.dp))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
                val acquisitionOverlayState =
                    mediaPresentation?.acquisitionState?.takeIf { preferAcquisitionStateOverlay }
                if (acquisitionOverlayState != null) {
                    AcquisitionStateIndicator(
                        state = acquisitionOverlayState,
                        lifecycle = mediaPresentation?.lifecycle,
                        modifier = Modifier.align(Alignment.TopStart),
                    )
                } else if (showOverlay) {
                    val color =
                        remember(item?.type) {
                            when (item?.type) {
                                SeerrItemType.MOVIE -> AppColors.Discover.Blue
                                SeerrItemType.TV -> AppColors.Discover.Purple
                                SeerrItemType.PERSON -> AppColors.Discover.Green
                                SeerrItemType.UNKNOWN -> Color.Black
                                null -> Color.Black
                            }.copy(alpha = .8f)
                        }
                    val text =
                        remember(item?.type) {
                            when (item?.type) {
                                SeerrItemType.MOVIE -> R.plurals.movies
                                SeerrItemType.TV -> R.plurals.tv_shows
                                SeerrItemType.PERSON -> R.plurals.people
                                SeerrItemType.UNKNOWN -> null
                                null -> null
                            }
                        }
                    text?.let {
                        Text(
                            text = pluralStringResource(it, 1),
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 10.sp,
                            modifier =
                                Modifier
                                    .align(Alignment.TopStart)
                                    .padding(4.dp)
                                    .background(
                                        color = color,
                                        shape = CircleShape,
                                    ).padding(4.dp),
                        )
                    }
                }
                posterOverlay?.invoke(this)
            }
        }
        if (showTitles) {
            SlidingCardText(focused) {
                Text(
                    text = item?.title ?: "",
                    maxLines = if (compactLabels) 2 else 1,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    style = if (compactLabels) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .then(if (compactLabels) Modifier.height(32.dp) else Modifier.enableMarquee(focusedAfterDelay)),
                )
                Text(
                    text = item?.releaseDate?.year?.toString() ?: "",
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Normal,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .enableMarquee(focusedAfterDelay),
                )
            }
        }
    }
}

@Composable
private fun WatchlistIndicator(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.watchlist_saved)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .padding(end = 4.dp, bottom = Cards.playedPercentHeight + 4.dp)
                .size(24.dp)
                .background(AppColors.TransparentBlack50, RoundedCornerShape(25))
                .semantics { contentDescription = label },
    ) {
        Text(
            text = "\uf02e",
            fontFamily = FontAwesome,
            fontSize = 16.sp,
            color = Color.White,
        )
    }
}

@Composable
fun AcquisitionStateIndicator(
    state: CardAcquisitionState,
    lifecycle: AcquisitionLifecycle? = null,
    modifier: Modifier = Modifier,
) {
    val text =
        lifecycle?.displayText() ?: when (state) {
            CardAcquisitionState.ACQUIRING -> stringResource(R.string.acquiring)
            CardAcquisitionState.QUEUEING -> stringResource(R.string.download_status_queueing)
            CardAcquisitionState.QUEUED -> stringResource(R.string.download_status_queued)
            CardAcquisitionState.FINISHING -> stringResource(R.string.download_status_finishing)
        }
    Box(
        modifier =
            modifier
                .padding(4.dp)
                .background(
                    when (lifecycle?.health) {
                        AcquisitionHealth.ERROR -> Color.Red
                        AcquisitionHealth.WARNING -> AppColors.Discover.Yellow
                        else -> AppColors.Discover.Purple
                    }.copy(alpha = .7f),
                    RoundedCornerShape(4.dp),
                ).padding(horizontal = 4.5.dp, vertical = 1.75.dp),
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 8.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun PendingIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .padding(4.dp)
                .border(
                    width = .5.dp,
                    color = AppColors.Discover.Yellow,
                    shape = CircleShape,
                ).background(
                    color = Color.White.copy(alpha = .85f),
                    shape = CircleShape,
                ).size(16.dp),
    ) {
        Text(
            text = stringResource(R.string.fa_bell),
            fontFamily = FontAwesome,
            fontSize = 10.sp,
            color = AppColors.Discover.Yellow,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
fun AvailableIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .padding(4.dp)
                .border(
                    width = .5.dp,
                    color = Color.White,
                    shape = CircleShape,
                ).background(
                    color = AppColors.Discover.Green.copy(alpha = .85f),
                    shape = CircleShape,
                ).size(16.dp),
    ) {
        Text(
            text = stringResource(R.string.fa_check),
            fontFamily = FontAwesome,
            fontSize = 10.sp,
            color = Color.White,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
fun PartiallyAvailableIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .padding(4.dp)
                .border(
                    width = .5.dp,
                    color = Color.White,
                    shape = CircleShape,
                ).background(
                    color = AppColors.Discover.Green.copy(alpha = .85f),
                    shape = CircleShape,
                ).size(16.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .size(width = 10.dp, height = 2.dp)
                    .background(
                        color = Color.White,
                        shape = CircleShape,
                    ),
        )
    }
}

@Composable
fun BlocklistedIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .padding(4.dp)
                .border(
                    width = .5.dp,
                    color = Color.White,
                    shape = CircleShape,
                ).background(
                    color = AppColors.Discover.Red.copy(alpha = .85f),
                    shape = CircleShape,
                ).size(16.dp),
    ) {
        Text(
            text = stringResource(R.string.fa_xmark),
            fontFamily = FontAwesome,
            fontSize = 10.sp,
            color = Color.White,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@PreviewTvSpec
@Composable
private fun Preview() {
    WholphinTheme {
        Column {
            PendingIndicator()
            AvailableIndicator()
            PartiallyAvailableIndicator()
            BlocklistedIndicator()
        }
    }
}
