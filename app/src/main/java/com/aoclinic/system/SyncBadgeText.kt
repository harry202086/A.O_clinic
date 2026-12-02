package com.aoclinic.system

fun syncBadgeText(pendingCount: Int, reviewableCount: Int, hasDeniedCollections: Boolean): String? {
    if (reviewableCount > 0 || hasDeniedCollections) {
        return "!"
    }
    if (pendingCount > 0) {
        return pendingCount.toString()
    }
    return null
}
