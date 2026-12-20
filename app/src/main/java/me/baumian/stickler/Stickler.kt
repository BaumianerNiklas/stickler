package me.baumian.stickler

import android.app.Application
import android.content.Context
import me.baumian.stickler.library.*
import me.baumian.stickler.settings.Settings
import kotlinx.coroutines.*

class Stickler : Application() {
    val cutout by lazy { me.baumian.stickler.editor.Cutout(this) }
    val settings by lazy { Settings(this) { withContext(Dispatchers.IO) { packs.notifyPublisherChanged() } } }
    val packs by lazy { Packs(this, lazy { LibraryDatabase.open(this) }) }
}

val Context.stickler
    get() = applicationContext as Stickler
