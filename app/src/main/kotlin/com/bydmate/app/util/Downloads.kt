package com.bydmate.app.util

import android.os.Environment
import java.io.File

object Downloads {
    fun dir(): File = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
}
