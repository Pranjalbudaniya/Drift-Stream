package com.drift.stream.di

import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.QualifierValue

/**
 * Typed Koin qualifier for the IO coroutine dispatcher.
 */
data object IoDispatcher : Qualifier {
    override val value: QualifierValue = "IoDispatcher"
}

/**
 * Typed Koin qualifier for the Default coroutine dispatcher.
 */
data object DefaultDispatcher : Qualifier {
    override val value: QualifierValue = "DefaultDispatcher"
}

/**
 * Typed Koin qualifier for the Main (Swing UI) coroutine dispatcher.
 */
data object MainDispatcher : Qualifier {
    override val value: QualifierValue = "MainDispatcher"
}
