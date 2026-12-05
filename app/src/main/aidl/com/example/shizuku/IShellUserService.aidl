package com.example.shizuku;

import com.example.shizuku.IShellOutputCallback;

interface IShellUserService {
    void executeShell(
        String requestId,
        String payload,
        boolean isScriptFile,
        IShellOutputCallback callback
    ) = 1;
    void cancelShell(String requestId) = 2;
    void destroy() = 16777114;
}
