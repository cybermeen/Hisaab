package com.example.hisaab.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.hisaab.HisaabApplication

/**
 * Creates a screen's ViewModel with the application object. [create] also receives the creation extras,
 * which is how a screen reads the arguments of its navigation route.
 */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: (CreationExtras, HisaabApplication) -> VM): VM =
    viewModel(factory = viewModelFactory { initializer { create(this, this[APPLICATION_KEY] as HisaabApplication) } })
