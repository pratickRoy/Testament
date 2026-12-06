package com.tbd.testament.auth.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hands links that opened the app (from MainActivity) to whoever handles sign-in.
 * Holds the latest link until it is taken, so a link that arrives before the
 * sign-in screen exists isn't lost.
 */
@Singleton
class EmailLinkInbox @Inject constructor() {

    private val _link = MutableStateFlow<String?>(null)
    val link: StateFlow<String?> = _link.asStateFlow()

    fun deliver(link: String) {
        _link.value = link
    }

    /** Returns the waiting link, if any, and clears it so it's handled only once. */
    fun take(): String? {
        val current = _link.value
        _link.value = null
        return current
    }
}
