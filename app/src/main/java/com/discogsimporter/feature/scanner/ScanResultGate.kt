package com.discogsimporter.feature.scanner

internal enum class ScanStatus { AIM, MULTIPLE, ERROR }

/** Called on the main callback executor; one invocation can produce at most one search. */
internal class ScanResultGate {
    private var completed = false

    fun accept(codes: List<String>, onBarcode: (String) -> Unit, onStatus: (ScanStatus) -> Unit) {
        if (completed) return
        val unique = codes.distinct()
        when {
            unique.size > 1 -> onStatus(ScanStatus.MULTIPLE)
            unique.isEmpty() -> onStatus(ScanStatus.AIM)
            else -> {
                completed = true
                onBarcode(unique.single())
            }
        }
    }
}
