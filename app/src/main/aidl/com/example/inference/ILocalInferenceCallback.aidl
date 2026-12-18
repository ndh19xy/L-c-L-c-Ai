package com.example.inference;

oneway interface ILocalInferenceCallback {
    void onSlotStateUpdated(
        int stateOrdinal,
        String modelId,
        String modelName,
        String expectedRuntime,
        String backendLabel,
        int contextSize,
        long estRamMb,
        String statusDetail,
        String errorDetail
    );
    void onDiagnosticStep(
        long timestampMs,
        long elapsedMs,
        String stepName,
        String status,
        String detail,
        long durationMs
    );
    void onToken(String requestId, String token);
    void onCompleted(String requestId, String fullText, long latencyMs, float tokensPerSec, String engineLabel);
    void onError(String requestId, String messageVi);
    void onProbeFinished(
        String requestId,
        boolean success,
        long ttftMs,
        long totalLatencyMs,
        float tokensPerSec,
        long ramDeltaMb,
        String backendUsed,
        String outputSnippet,
        String errorDetail
    );
}
