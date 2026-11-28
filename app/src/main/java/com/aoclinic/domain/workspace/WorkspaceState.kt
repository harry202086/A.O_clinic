package com.aoclinic.domain.workspace

enum class WorkspaceState {
    LOADING,
    READY,
    SAVING,
    COMPLETING,
    CANCELLING,
    REACTIVATING,
    ERROR,
    UNAUTHORIZED,
    OFFLINE_PENDING,
    SAVED,
    COMPLETED,
    CANCELLED
}
