package com.genius.snapscribe.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

fun requiredMediaPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

fun hasFullMediaPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, requiredMediaPermission()) ==
        PackageManager.PERMISSION_GRANTED

fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

fun requiredMediaPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 34) arrayOf(requiredMediaPermission(), Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    else arrayOf(requiredMediaPermission())

fun hasMediaPermission(context: Context): Boolean =
    canIndexMedia(Build.VERSION.SDK_INT, hasFullMediaPermission(context), Build.VERSION.SDK_INT >= 34 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) ==
            PackageManager.PERMISSION_GRANTED)

internal fun canIndexMedia(api: Int, full: Boolean, selected: Boolean) = full || (api >= 34 && selected)
