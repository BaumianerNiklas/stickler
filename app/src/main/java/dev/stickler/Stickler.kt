package dev.stickler

import android.app.Application
import android.content.Context
import dev.stickler.library.*
import dev.stickler.settings.Settings

class Stickler : Application() {
    val settings by lazy { Settings(this) }
    val packs by lazy { Packs(this, lazy { LibraryDatabase.open(this) }) }
}

val Context.stickler
    get() = applicationContext as Stickler
