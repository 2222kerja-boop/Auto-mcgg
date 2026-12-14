package com.example.mcggassistant

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.mcggassistant.config.AssistantConfig
import com.example.mcggassistant.config.ConfigRepository
import kotlinx.coroutines.flow.StateFlow

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ConfigRepository(application)
    val config: StateFlow<AssistantConfig> = repository.config

    fun updateConfig(transform: (AssistantConfig) -> AssistantConfig) = repository.update(transform)
    fun saveLineup(): Boolean = repository.saveLineup()
    fun loadLineup(name: String): Boolean = repository.loadLineup(name)
}
