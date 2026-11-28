package com.aoclinic.system

import android.util.Log
import com.aoclinic.domain.RuntimeMetric
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PRODUCTION TELEMETRY & OBSERVABILITY (Sprint 5.3 Phase 10).
 * Measures system performance, rebuild durations, and sync convergence timing.
 */
@Singleton
class TelemetryService @Inject constructor() {
    private val tag = "Telemetry"
    private val metrics = ConcurrentHashMap<String, MutableList<RuntimeMetric>>()

    /**
     * Records a performance metric.
     */
    fun record(name: String, value: Double) {
        val metric = RuntimeMetric(name, value)
        metrics.getOrPut(name) { mutableListOf() }.add(metric)
        
        // Log for production monitoring
        if (value > 1000) { // Log slow operations (>1s) as warnings
            Log.w(tag, "SLOW_OPERATION: $name took ${value}ms")
        } else {
            Log.d(tag, "METRIC: $name = ${value}ms")
        }

        // Keep history bounded for memory safety
        if (metrics[name]!!.size > 100) {
            metrics[name]!!.removeAt(0)
        }
    }

    /**
     * Gets summary statistics for a specific metric.
     */
    fun getStats(name: String): Map<String, Double> {
        val list = metrics[name] ?: return emptyMap()
        if (list.isEmpty()) return emptyMap()
        
        val avg = list.map { it.value }.average()
        val max = list.map { it.value }.maxOrNull() ?: 0.0
        
        return mapOf(
            "avg" to avg,
            "max" to max,
            "count" to list.size.toDouble()
        )
    }

    /**
     * Diagnostic dump of all captured performance metrics.
     */
    fun dumpMetrics(): Map<String, Any> {
        return metrics.mapValues { (name, _) -> getStats(name) }
    }
}
