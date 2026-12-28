package com.genius.snapscribe.util

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.provider.CalendarContract
import androidx.core.net.toUri
import com.genius.snapscribe.R
import com.genius.snapscribe.domain.model.QuickAction
import com.genius.snapscribe.domain.model.QuickActionType

fun shareText(
    context: Context,
    title: String,
    text: String,
): Boolean = runCatching {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(sendIntent, title).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}.isSuccess

fun openMaps(
    context: Context,
    address: String,
): Boolean = runCatching {
    val uri = "geo:0,0?q=${Uri.encode(address)}".toUri()
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}.isSuccess

fun openUrl(
    context: Context,
    rawUrl: String,
): Boolean = runCatching {
    val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
        rawUrl
    } else {
        "https://$rawUrl"
    }
    val intent = Intent(Intent.ACTION_VIEW, normalized.toUri()).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}.isSuccess

fun addCalendarEvent(
    context: Context,
    title: String,
    description: String,
): Boolean = runCatching {
    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, title)
        putExtra(CalendarContract.Events.DESCRIPTION, description)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}.isSuccess

fun dialPhone(
    context: Context,
    phoneNumber: String,
): Boolean = runCatching {
    val cleanNumber = phoneNumber.replace(Regex("[^0-9+]"), "")
    val intent = Intent(Intent.ACTION_DIAL, "tel:$cleanNumber".toUri()).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}.isSuccess

fun executeQuickAction(
    context: Context,
    resources: Resources,
    action: QuickAction,
    snapTitle: String,
    intentUnavailableMsg: String,
    onShowMessage: (String) -> Unit,
) {
    when (action.type) {
        QuickActionType.COPY_AMOUNT,
        QuickActionType.COPY_PASSWORD,
        QuickActionType.COPY_RESI,
        QuickActionType.COPY_TEXT -> {
            copyToClipboard(
                context = context,
                label = snapTitle,
                text = action.payload,
                isSensitive = action.type.isSensitive,
            )
            onShowMessage(resources.getString(R.string.snackbar_copied))
        }
        QuickActionType.OPEN_MAPS -> {
            if (!openMaps(context, action.payload)) onShowMessage(intentUnavailableMsg)
        }
        QuickActionType.OPEN_LINK -> {
            if (!openUrl(context, action.payload)) onShowMessage(intentUnavailableMsg)
        }
        QuickActionType.ADD_CALENDAR -> {
            if (!addCalendarEvent(context, snapTitle, action.payload)) onShowMessage(intentUnavailableMsg)
        }
        QuickActionType.CALL_PHONE -> {
            if (!dialPhone(context, action.payload)) onShowMessage(intentUnavailableMsg)
        }
    }
}
