package com.github.damontecres.wholphin.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.PreparedSubtitleIssue
import com.github.damontecres.wholphin.services.SubtitleIssuePreflight
import com.github.damontecres.wholphin.services.SubtitleIssueReason
import com.github.damontecres.wholphin.services.SubtitleIssueReportResult
import com.github.damontecres.wholphin.services.SubtitleIssueReportService
import com.github.damontecres.wholphin.services.SubtitleIssueStatus
import com.github.damontecres.wholphin.services.SubtitleIssueStatusValue
import com.github.damontecres.wholphin.services.supportsSubtitleIssueReport
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemKind

internal data class SubtitleIssueActionPresentation(
    val status: SubtitleIssueStatus,
    val label: Int,
)

internal fun subtitleIssueActionPresentation(
    type: BaseItemKind,
    value: SubtitleIssueStatusValue?,
): SubtitleIssueActionPresentation {
    val exact = value?.exact ?: SubtitleIssueStatus.UNKNOWN
    val aggregate = value?.aggregate ?: SubtitleIssueStatus.UNKNOWN
    if (type != BaseItemKind.SERIES && type != BaseItemKind.SEASON) {
        return when (exact) {
            SubtitleIssueStatus.OPEN -> SubtitleIssueActionPresentation(SubtitleIssueStatus.OPEN, R.string.subtitle_reported_action)
            SubtitleIssueStatus.RESOLVED -> SubtitleIssueActionPresentation(SubtitleIssueStatus.RESOLVED, R.string.subtitle_resolved_action)
            SubtitleIssueStatus.NONE -> SubtitleIssueActionPresentation(SubtitleIssueStatus.NONE, R.string.report_subtitle_issue)
            SubtitleIssueStatus.UNKNOWN -> SubtitleIssueActionPresentation(SubtitleIssueStatus.UNKNOWN, R.string.report_subtitle_issue)
        }
    }
    if (exact == SubtitleIssueStatus.OPEN) {
        return SubtitleIssueActionPresentation(SubtitleIssueStatus.OPEN, R.string.subtitle_reported_action)
    }
    return when (aggregate) {
        SubtitleIssueStatus.OPEN -> {
            SubtitleIssueActionPresentation(
                SubtitleIssueStatus.OPEN,
                if (type == BaseItemKind.SERIES) R.string.subtitle_issues_in_series else R.string.subtitle_issues_in_season,
            )
        }

        SubtitleIssueStatus.RESOLVED -> {
            SubtitleIssueActionPresentation(
                SubtitleIssueStatus.RESOLVED,
                if (exact == SubtitleIssueStatus.RESOLVED) R.string.subtitle_resolved_action else R.string.subtitle_issues_resolved,
            )
        }

        SubtitleIssueStatus.NONE -> {
            if (exact == SubtitleIssueStatus.RESOLVED) {
                SubtitleIssueActionPresentation(SubtitleIssueStatus.RESOLVED, R.string.subtitle_resolved_action)
            } else if (exact == SubtitleIssueStatus.NONE) {
                SubtitleIssueActionPresentation(SubtitleIssueStatus.NONE, R.string.report_subtitle_issue)
            } else {
                SubtitleIssueActionPresentation(SubtitleIssueStatus.UNKNOWN, R.string.report_subtitle_issue)
            }
        }

        SubtitleIssueStatus.UNKNOWN -> {
            SubtitleIssueActionPresentation(SubtitleIssueStatus.UNKNOWN, R.string.report_subtitle_issue)
        }
    }
}

internal suspend fun showSubtitleIssueReportResult(
    context: Context,
    result: SubtitleIssueReportResult,
) {
    subtitleIssueMessage(result)?.let { showToast(context, context.getString(it)) }
}

internal fun subtitleIssueMessage(result: SubtitleIssueReportResult): Int? =
    when (result) {
        SubtitleIssueReportResult.CREATED -> R.string.subtitle_report_created
        SubtitleIssueReportResult.ALREADY_REPORTED -> R.string.subtitle_report_duplicate
        SubtitleIssueReportResult.AUTHENTICATION_REQUIRED -> R.string.subtitle_report_authentication
        SubtitleIssueReportResult.PERMISSION_DENIED -> R.string.subtitle_report_permission
        SubtitleIssueReportResult.INTEGRATION_UNAVAILABLE -> R.string.subtitle_report_unavailable
        SubtitleIssueReportResult.INVALID_ITEM -> R.string.subtitle_report_invalid_item
        SubtitleIssueReportResult.RATE_LIMITED -> R.string.subtitle_report_rate_limited
        SubtitleIssueReportResult.NETWORK_ERROR -> R.string.subtitle_report_network_error
        SubtitleIssueReportResult.SERVER_ERROR -> R.string.subtitle_report_server_error
        SubtitleIssueReportResult.STATUS_UNAVAILABLE -> R.string.subtitle_report_status_error
        SubtitleIssueReportResult.SESSION_CHANGED -> R.string.subtitle_report_session_changed
        SubtitleIssueReportResult.ALREADY_PENDING -> null
    }

/** Starts the read when Details has an item, independently of whether its lazy ribbon action is composed. */
@Composable
fun SubtitleIssueStatusObserver(
    item: BaseItem,
    service: SubtitleIssueReportService,
) {
    val session by service.currentSession.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(item.id, session) {
        // A newly composed Details page is a new entry too, even when its cache is still valid.
        val refresh =
            if (session == null) {
                service.clearStatus()
                null
            } else {
                scope.launch { service.status(item, fresh = true) }
            }
        onPauseOrDispose { refresh?.cancel() }
    }
}

/** Shared preflight and reason choice for Details buttons and long-press shortcuts. */
@Composable
fun SubtitleIssueReportHost(
    item: BaseItem?,
    service: SubtitleIssueReportService,
    onDismiss: () -> Unit,
) {
    if (item == null) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val missingFocus = remember(item.id) { FocusRequester() }
    var prepared by remember(item.id) { mutableStateOf<PreparedSubtitleIssue?>(null) }
    var submitting by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) {
        val result =
            try {
                service.preflight(item)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                SubtitleIssuePreflight.Rejected(SubtitleIssueReportResult.STATUS_UNAVAILABLE)
            }
        when (result) {
            is SubtitleIssuePreflight.Ready -> {
                prepared = result.prepared
            }

            is SubtitleIssuePreflight.Rejected -> {
                showSubtitleIssueReportResult(context, result.result)
                onDismiss()
            }
        }
    }
    prepared?.let { ready ->
        BasicDialog(onDismissRequest = { if (!submitting) onDismiss() }) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.CenterHorizontally),
                modifier = Modifier.widthIn(min = 232.dp).padding(16.dp),
            ) {
                fun submit(reason: SubtitleIssueReason) {
                    if (submitting) return
                    submitting = true
                    scope.launch {
                        try {
                            val result = service.submit(item, ready, reason)
                            showSubtitleIssueReportResult(context, result)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            showSubtitleIssueReportResult(context, SubtitleIssueReportResult.SERVER_ERROR)
                        } finally {
                            onDismiss()
                        }
                    }
                }
                ExpandableFaButton(
                    title = R.string.subtitle_reason_missing,
                    iconStringRes = R.string.fa_ban,
                    singleLine = true,
                    onClick = { submit(SubtitleIssueReason.MISSING) },
                    modifier = Modifier.focusRequester(missingFocus),
                )
                ExpandableFaButton(
                    title = R.string.subtitle_reason_out_of_sync,
                    iconStringRes = R.string.fa_clock,
                    singleLine = true,
                    onClick = { submit(SubtitleIssueReason.OUT_OF_SYNC) },
                )
            }
        }
        LaunchedEffect(ready) { missingFocus.tryRequestFocus() }
    }
}

/** Focusable throughout submission, so completion never moves focus to another action. */
@Composable
fun SubtitleIssueReportAction(
    item: BaseItem,
    service: SubtitleIssueReportService,
    modifier: Modifier = Modifier,
) {
    if (!supportsSubtitleIssueReport(item)) return
    val focusRequester = remember(item.id) { FocusRequester() }
    var active by remember(item.id) { mutableStateOf(false) }
    var restoreFocus by remember(item.id) { mutableStateOf(false) }
    val statuses by service.statuses.collectAsState()
    val scopes by service.statusScopes.collectAsState()
    val statusSession by service.statusSession.collectAsState()
    val session by service.currentSession.collectAsState(initial = null)
    val value = if (statusSession === session) scopes[item.id]?.let(statuses::get) else null
    val presentation = subtitleIssueActionPresentation(item.type, value)
    LaunchedEffect(active) {
        if (!active && restoreFocus) {
            focusRequester.tryRequestFocus()
            restoreFocus = false
        }
    }
    ExpandableFaButton(
        title = presentation.label,
        iconStringRes = R.string.fa_closed_captioning,
        iconColor = subtitleIssueStatusColor(presentation.status),
        modifier = modifier.focusRequester(focusRequester),
        onClick = { if (!active) active = true },
    )
    SubtitleIssueReportHost(
        item = item.takeIf { active },
        service = service,
        onDismiss = {
            restoreFocus = true
            active = false
        },
    )
}

internal fun subtitleIssueStatusColor(status: SubtitleIssueStatus): Color =
    when (status) {
        SubtitleIssueStatus.OPEN -> Color(0xFFFFC107)
        SubtitleIssueStatus.RESOLVED -> Color(0xFF4CAF50)
        SubtitleIssueStatus.NONE, SubtitleIssueStatus.UNKNOWN -> Color.Unspecified
    }
