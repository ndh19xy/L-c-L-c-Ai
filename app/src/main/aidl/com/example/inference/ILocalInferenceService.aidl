package com.example.inference;

import com.example.inference.ILocalInferenceCallback;

interface ILocalInferenceService {
    void registerCallback(ILocalInferenceCallback callback);
    void unregisterCallback(ILocalInferenceCallback callback);
    String ping();
    String verifyRuntime(String runtimeTypeName);
    String loadModel(
        String modelId,
        String modelPath,
        String backendName,
        int contextSize,
        boolean thinkingMode
    );
    String unloadModel();
    void cancelOperation();
    void startGenerate(
        String requestId,
        String userText,
        String systemPrompt,
        String memoryContext,
        String documentContext,
        String recentHistoryJson,
        int maxOutputTokens
    );
    void runMinimalProbe(
        String requestId,
        String modelId,
        String modelPath,
        String backendName,
        int contextSize,
        int maxOutputTokens
    );
    long getNativeHeapAllocatedMb();
    String getActiveModelId();
    boolean isModelLoaded();
}
