package com.app.finnote

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.app.finnote.data.DataStore
import com.app.finnote.data.repository.FinNoteRepository
import com.app.finnote.ui.viewmodel.ViewModelFactory

class FinNoteApp : Application() {
    val repository: FinNoteRepository by lazy {
        FinNoteRepository(DataStore)
    }

    val viewModelFactory: ViewModelFactory by lazy {
        ViewModelFactory(repository, DataStore)
    }

    override fun onCreate() {
        super.onCreate()
        DataStore.init(this)
        // Terapkan pilihan tema tersimpan sebelum Activity pertama inflate; gagal → ikuti sistem.
        try {
            AppCompatDelegate.setDefaultNightMode(
                com.app.finnote.util.ThemeManager.delegateFor(DataStore.getThemeMode())
            )
        } catch (_: Exception) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        }
    }
}