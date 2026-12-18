package com.slowbuild.hyperoscustom

import android.app.AppOpsManager
import android.content.Context
import java.lang.reflect.Method

/** Vendor AppOps are read-only and best-effort; unreadable modes remain UNKNOWN. */
internal object AutostartStatusReader {
    enum class Status {
        ENABLED, PARTIAL, DISABLED, UNKNOWN;
        val isOff get() = this == PARTIAL || this == DISABLED
    }
    private val checkOpMethod: Method? by lazy {
        try { AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType, String::class.java) }
        catch (_: ReflectiveOperationException) { null }
        catch (_: RuntimeException) { null }
    }
    fun check(context: Context, packageName: String): Status = try {
        check(context, packageName, context.packageManager.getApplicationInfo(packageName, 0).uid)
    } catch (_: Exception) { Status.UNKNOWN }

    fun check(context: Context, packageName: String, uid: Int): Status {
        val manager = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return Status.UNKNOWN
        val method = checkOpMethod ?: return Status.UNKNOWN
        fun mode(op: Int): Int? = try { method.invoke(manager, op, uid, packageName) as? Int }
            catch (_: ReflectiveOperationException) { null }
            catch (_: RuntimeException) { null }
        return combine(mode(10008), mode(10053))
    }
    internal fun combine(primary: Int?, switch: Int?): Status = when {
        primary == AppOpsManager.MODE_ALLOWED && switch == AppOpsManager.MODE_ALLOWED -> Status.ENABLED
        primary == AppOpsManager.MODE_IGNORED && switch == AppOpsManager.MODE_IGNORED -> Status.DISABLED
        (primary == AppOpsManager.MODE_ALLOWED && switch == AppOpsManager.MODE_IGNORED) ||
            (primary == AppOpsManager.MODE_IGNORED && switch == AppOpsManager.MODE_ALLOWED) -> Status.PARTIAL
        else -> Status.UNKNOWN
    }
}
