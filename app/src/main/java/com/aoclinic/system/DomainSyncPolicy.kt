package com.aoclinic.system

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Minimal Sync Foundation: Unified extension point for per-domain synchronization and conflict policies.
 * Preserves existing fallback LWW behavior (remote.version >= local.version) for all unmigrated domains.
 */
interface DomainSyncPolicy {
    val supportedCollections: Set<String>
    suspend fun resolveConflict(collection: String, documentId: String, remoteVersion: Long, localVersion: Long): Boolean
}

@Singleton
class DefaultDomainSyncPolicy @Inject constructor() : DomainSyncPolicy {
    override val supportedCollections: Set<String> = emptySet()

    override suspend fun resolveConflict(collection: String, documentId: String, remoteVersion: Long, localVersion: Long): Boolean {
        return remoteVersion >= localVersion
    }
}

@Singleton
class SyncPolicyDispatcher @Inject constructor(
    private val defaultPolicy: DefaultDomainSyncPolicy
) {
    private val policies: Map<String, DomainSyncPolicy> = emptyMap()

    suspend fun shouldApplyRemoteUpdate(collection: String, documentId: String, remoteVersion: Long, localVersion: Long): Boolean {
        val policy = policies[collection] ?: defaultPolicy
        return policy.resolveConflict(collection, documentId, remoteVersion, localVersion)
    }
}
