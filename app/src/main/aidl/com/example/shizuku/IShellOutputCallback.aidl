package com.example.shizuku;

interface IShellOutputCallback {
    void onOutput(String requestId, boolean isStderr, String text);
    void onComplete(String requestId, int exitCode, String errorMessage);
}
