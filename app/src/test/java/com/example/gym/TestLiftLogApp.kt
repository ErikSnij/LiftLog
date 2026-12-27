package com.example.gym

import androidx.work.Configuration

/** The app without its background sync: work is accepted and never run. */
class TestLiftLogApp : LiftLogApp(), Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setExecutor { }.setTaskExecutor { }.build()
}
