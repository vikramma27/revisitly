package com.revisitly.app

import android.app.Application
import com.revisitly.app.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** What lives as long as the app does. Nothing starts before it is asked for. */
class Revisitly : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store by lazy { Store(this, scope) }
    val sound by lazy { Sound(this, store) }
    val mind by lazy { Mind(this, store) }
    val reader by lazy { Reader(store) }
    val sync by lazy { Sync(this, store) }
}
