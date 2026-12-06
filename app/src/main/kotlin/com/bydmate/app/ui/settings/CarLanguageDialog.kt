package com.bydmate.app.ui.settings

import android.content.Context
import android.content.Intent

private const val CAR_LOCALE_ACTION = "android.settings.LOCALE_SETTINGS1"

/** The factory BYD language dialog (UI7 only): shown only where the firmware ships it; we never write the locale. */
fun carLanguageDialogAvailable(context: Context): Boolean =
    context.packageManager.resolveActivity(Intent(CAR_LOCALE_ACTION), 0) != null

fun openCarLanguageDialog(context: Context): Boolean = runCatching {
    context.startActivity(Intent(CAR_LOCALE_ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess
