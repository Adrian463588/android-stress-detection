/*
 * Copyright 2026 The Stress Detector contributors
 * SPDX-License-Identifier: Apache-2.0
 *
 * Restores MediaPipe's public-source dummy logger factory for the Android
 * Tasks Core artifact. See mediapipe/tasks/java/com/google/mediapipe/tasks/core/BUILD.
 */
package com.google.mediapipe.tasks.core.logging;

import android.content.Context;

public final class TasksStatsLoggerFactory {
    private TasksStatsLoggerFactory() {}

    public static TasksStatsLogger create(Context context, String taskName, String mode) {
        return TasksStatsDummyLogger.create(context, taskName, mode);
    }
}
