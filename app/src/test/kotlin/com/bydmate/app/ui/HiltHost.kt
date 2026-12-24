package com.bydmate.app.ui

import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModel
import dagger.hilt.android.components.ViewModelComponent
import dagger.hilt.android.internal.builders.ViewModelComponentBuilder
import dagger.hilt.android.internal.lifecycle.HiltViewModelFactory
import dagger.hilt.internal.GeneratedComponent
import dagger.hilt.internal.GeneratedComponentManager
import java.lang.reflect.Proxy
import javax.inject.Provider

/** Stands in for the Hilt activity: `hiltViewModel()` of any screen in it gets the ready one from [models]. */
class HiltHost : ComponentActivity(), GeneratedComponentManager<Any> {

    override fun generatedComponent(): Any = component

    companion object {
        var models: Map<Class<out ViewModel>, ViewModel> = emptyMap()

        /** Every Hilt component on the way to a view model in one object. */
        private val component: Any by lazy {
            // Not public in Hilt, so it can only be named by text.
            val ofActivity = Class.forName("dagger.hilt.android.internal.lifecycle.HiltViewModelFactory\$ActivityCreatorEntryPoint")
            val types = arrayOf(
                ofActivity, HiltViewModelFactory.ViewModelFactoriesEntryPoint::class.java,
                ViewModelComponentBuilder::class.java, ViewModelComponent::class.java, GeneratedComponent::class.java,
            )
            Proxy.newProxyInstance(ofActivity.classLoader, types) { self, method, _ ->
                when (method.name) {
                    "getViewModelKeys" -> models.mapValues { true }
                    "getHiltViewModelMap" -> models.mapValues { (_, model) -> Provider { model } }
                    "getHiltViewModelAssistedMap" -> emptyMap<Class<*>, Any>()
                    "getViewModelComponentBuilder", "savedStateHandle", "viewModelLifecycle", "build" -> self
                    else -> error("not expected: $method")
                }
            }
        }
    }
}
