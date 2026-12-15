package nz.mega.android.bindingsample.features

import nz.mega.sdk.MegaApiAndroid
import java.util.Collections
import java.util.WeakHashMap

/** Do not retain account authorization in public-folder sessions after sign-out. */
object PublicSessions {
    private val sessions = Collections.newSetFromMap(WeakHashMap<MegaApiAndroid, Boolean>())
    @Synchronized fun register(api: MegaApiAndroid) { sessions.add(api) }
    @Synchronized fun clearAccountAuth() { sessions.toList().forEach { it.setAccountAuth(null) } }
}
