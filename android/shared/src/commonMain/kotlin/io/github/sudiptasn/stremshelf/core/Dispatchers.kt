package io.github.sudiptasn.stremshelf.core

import kotlinx.coroutines.CoroutineDispatcher

/** `ioDispatcher` (it is not in kotlinx.coroutines' common API). */
expect val ioDispatcher: CoroutineDispatcher
